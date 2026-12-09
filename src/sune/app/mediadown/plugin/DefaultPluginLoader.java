package sune.app.mediadown.plugin;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.nio.MappedByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BinaryOperator;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import sune.app.mediadown.MediaDownloader;
import sune.app.mediadown.Shared;
import sune.app.mediadown.event.Event;
import sune.app.mediadown.event.EventRegistry;
import sune.app.mediadown.event.Listener;
import sune.app.mediadown.event.PluginLoaderEvent;
import sune.app.mediadown.exception.PluginDependencyException;
import sune.app.mediadown.language.Language;
import sune.app.mediadown.language.Translation;
import sune.app.mediadown.plugin.PluginMemory.MemoryFile;
import sune.app.mediadown.update.Version;
import sune.app.mediadown.util.NIO;
import sune.app.mediadown.util.Pair;
import sune.app.mediadown.util.Utils;
import sune.app.mediadown.util.unsafe.Reflection;
import sune.util.load.ModuleLazyLoader;
import sune.util.load.RootAnalyzingClassLoader;
import sune.util.memory.GrowableMemory;
import sune.util.memory.MemoryPointer;
import sune.util.ssdf2.SSDF;

// Package-private
final class DefaultPluginLoader implements PluginLoader {
	
	private final Map<String, PluginFile> loadedPlugins = new LinkedHashMap<>();
	private final EventRegistry<PluginLoaderEvent> eventRegistry = new EventRegistry<>();
	
	// Allow package-only instantiation
	DefaultPluginLoader() {
	}
	
	private static final boolean isLanguageFile(String entryName) {
		return entryName.endsWith(".ssdf") && Utils.OfPath.dirPath(entryName).endsWith("language");
	}
	
	private static final BinaryOperator<String> languageFileReducer(String langName) {
		return ((r, f) -> Utils.OfPath.fileName(f).equals(langName) ? f : r);
	}
	
	/** @since 00.02.09 */
	private static final <T> T newInstance(String className)
			throws InstantiationException,
			       IllegalAccessException,
			       IllegalArgumentException,
			       InvocationTargetException,
			       NoSuchMethodException,
			       SecurityException,
			       ClassNotFoundException,
			       NoSuchFieldException {
		Class<?> clazz = Class.forName(className);
		Constructor<?> constructor = Reflection.getConstructor(clazz);
		return Reflection.newInstance(constructor);
	}
	
	private static final void initPluginMemory(PluginFile file) throws Exception {
		try(ZipFile zip = new ZipFile(new File(file.getPath()))) {
			// Initialize all resources
			PluginMemory memory = new PluginMemory(new ClearableGrowableMemory());
			memory.open();
			
			List<String> languageFiles = new ArrayList<>();
			Enumeration<? extends ZipEntry> entries = zip.entries();
			ZipEntry theEntry;
			String path;
			
			while(entries.hasMoreElements()) {
				theEntry = entries.nextElement();
				path = theEntry.getName();
				
				if(isLanguageFile(path)) {
					// Add the potential language file to the collection of them
					languageFiles.add(path);
				} else if(!path.endsWith(".class")) {
					// Load any other non-class resource
					long pos = memory.getPosition();
					int size = 0;
					
					try(InputStream stream = zip.getInputStream(theEntry)) {
						byte[] buf = new byte[8192];
						
						for(int len; (len = stream.read(buf)) != -1;) {
							memory.put(buf, 0, len);
							size += len;
						}
					}
					
					MemoryPointer pointer = new MemoryPointer(pos, size);
					MemoryFile memoryFile = new MemoryFile(pointer, path, Utils.OfPath.baseName(path));
					memory.addFile(memoryFile);
				}
			}
			
			file.setMemory(memory);
			
			// Initialize the language file
			Language appLanguage = MediaDownloader.language();
			if(appLanguage != null) {
				String langName = appLanguage.name();
				// Replace auto language with the local one
				if(langName.equalsIgnoreCase("auto")) {
					langName = MediaDownloader.Languages.localLanguage().name();
				}
				
				String filePath = languageFiles.stream().reduce(null, languageFileReducer(langName));
				if(filePath == null) {
					// No language file was found for the current language, therefore
					// try to find the language file for the default language.
					filePath = languageFiles.stream().reduce(null, languageFileReducer("english"));
				}
				
				// Care about the language file only when it is found for current or default language
				if(filePath != null) {
					ZipEntry entryLang = zip.getEntry(filePath);
					
					try(InputStream stream = zip.getInputStream(entryLang)) {
						MediaDownloader.translation().combine(new Translation(stream));
					}
				}
			}
		}
	}
	
	private static final void initPluginInstance(PluginFile file) throws Exception {
		file.setInstance(newInstance(file.getPlugin().className()));
	}
	
	private static final void initPlugin(PluginFile file) throws Exception {
		file.getInstance().init();
		
		// Only allow single setting of plugin configuration (either bootstrap or regular)
		if(file.getConfiguration().isEmpty()) {
			initConfiguration(file, file.getInstance().configuration());
		}
	}
	
	private static final void initConfiguration(PluginFile file, PluginConfiguration.Builder configuration)
			throws Exception {
		if(configuration == null) {
			return;
		}
		
		// Load the plugin configuration, if it already exists
		Path configPath = NIO.localPath("resources/config/" + file.getPlugin().instance().name() + ".ssdf");
		// Always specify the configuration's path
		configuration.path(configPath);
		
		if(NIO.exists(configPath)) {
			configuration.loadData(SSDF.read(configPath.toFile()));
		}
		
		PluginInstance instance = file.getPluginInstance();
		
		if(instance != null) {
			instance.beforeBuildConfiguration();
		}
		
		file.setConfiguration(configuration.build());
		
		if(instance != null) {
			instance.afterBuildConfiguration();
		}
	}
	
	private static final void disposePluginMemory(PluginFile file) {
		PluginMemory memory;
		if((memory = file.getMemory()) != null) {
			memory.close();
		}
	}
	
	private static final void disposePluginInstance(PluginFile file) throws Exception {
		file.setInstance(null);
		file.setBootstrapInstance(null);
	}
	
	private static final void disposePlugin(PluginFile file) throws Exception {
		file.getInstance().dispose();
		
		PluginBootstrapBase instanceBootstrap;
		if((instanceBootstrap = file.getBootstrapInstance()) != null) {
			instanceBootstrap.dispose();
		}
	}
	
	private static final void dispose(PluginFile file) throws Exception {
		disposePlugin(file);
		disposePluginInstance(file);
		disposePluginMemory(file);
	}
	
	private static final void loadClassFromZIP(ClassLoader classLoader, Path path, String className) throws Exception {
		try(ZipFile file = new ZipFile(path.toFile(), Shared.CHARSET)) {
			(new PluginRootClassLoader(classLoader, file)).loadClass(PluginRootClassLoader.classNameToPath(className));
		}
	}
	
	/** @since 00.02.08 */
	private final <V> void call(Event<PluginLoaderEvent, V> event, V value) {
		eventRegistry.call(event, value);
	}
	
	/** @since 00.02.09 */
	private static final Collection<String> dependencyNames(Plugin plugin) {
		List<String> names = new ArrayList<>();
		
		for(String specification : plugin.dependencies()) {
			String name = PluginDependencies.nameOf(specification);
			
			if(name != null) {
				names.add(name);
			}
		}
		
		return names;
	}
	
	/** @since 00.02.09 */
	private static final PluginFile findByName(Collection<PluginFile> plugins, String name) {
		for(PluginFile plugin : plugins) {
			if(plugin.getPlugin().instance().name().equals(name)) {
				return plugin;
			}
		}
		
		return null;
	}
	
	/** @since 00.02.09 */
	private final void checkDependencies(Plugin plugin, Collection<PluginFile> all, Set<PluginFile> attempted) {
		for(PluginDependencies.Dependency dependency : PluginDependencies.parse(plugin.dependencies())) {
			PluginFile loaded = loadedPlugins.get(dependency.name());
			
			if(loaded == null) {
				PluginFile candidate = findByName(all, dependency.name());
				String reason;
				
				if(candidate == null) {
					reason = "is not available";
				} else if(attempted.contains(candidate)) {
					reason = "could not be loaded";
				} else {
					reason = "is part of a circular dependency";
				}
				
				throw new PluginDependencyException(
					"Unresolved dependency " + dependency + ": plugin '" + dependency.name() + "' " + reason
				);
			}
			
			String loadedVersion = loaded.getPlugin().instance().version();
			Version version = Version.of(loadedVersion);
			
			if(version == Version.UNKNOWN || !dependency.matches(version)) {
				throw new PluginDependencyException(
					"Unresolved dependency " + dependency + ": found version " + loadedVersion
				);
			}
		}
	}
	
	@Override
	public final void load(Collection<PluginFile> plugins) throws Exception {
		if(plugins == null) {
			throw new IllegalArgumentException("Plugins cannot be null");
		}
		
		ClassLoader loader = ClassLoader.getSystemClassLoader();
		Set<PluginFile> cannotLoad = new LinkedHashSet<>();
		Set<PluginFile> attempted = new HashSet<>();
		
		List<PluginFile> ordered = PluginDependencies.sort(
			List.copyOf(plugins),
			(p) -> p.getPlugin().instance().name(),
			(p) -> dependencyNames(p.getPlugin().instance())
		);
		
		for(PluginFile plugin : ordered) {
			call(PluginLoaderEvent.LOADING, plugin);
			
			PluginLoaderContext.setContext(plugin);
			Path path = Path.of(plugin.getPath());
			boolean loaded = false;
			
			try {
				if(!Files.exists(path)) {
					continue;
				}
				
				// Get the module name from the plugin's annotation or its file name
				Plugin annPlugin = plugin.getPlugin().instance();
				String moduleName = annPlugin.moduleName();
				
				if(moduleName.isEmpty()) {
					moduleName = annPlugin.name().replace('_', '.');
				}
				
				if(loadedPlugins.containsKey(annPlugin.name())) {
					throw new IllegalStateException("Plugin '" + annPlugin.name() + "' is already loaded");
				}
				
				checkDependencies(annPlugin, plugins, attempted);
				
				// Check for bootstrap plugin
				AnnotatedClass<PluginBootstrap> bootstrap = plugin.getPluginBootstrap();
				if(bootstrap != null) {
					String bootstrapClassName = plugin.getPluginBootstrap().className();
					loadClassFromZIP(loader, path, bootstrapClassName);
					
					PluginBootstrapBase instanceBootstrap = newInstance(bootstrapClassName);
					plugin.setBootstrapInstance(instanceBootstrap);
					
					// Try to initialize configuration early (before init()), it can be null
					initConfiguration(plugin, instanceBootstrap.configuration());
					instanceBootstrap.init();
				}
				
				// Load the plugin itself as a separate module
				ModuleLazyLoader.loadModule(path, moduleName, loader);
				
				initPluginMemory(plugin);
				initPluginInstance(plugin);
				initPlugin(plugin);
				loadedPlugins.put(annPlugin.name(), plugin);
				loaded = true;
			} catch(Exception ex) {
				call(PluginLoaderEvent.ERROR_LOAD, new Pair<>(plugin, ex));
			} finally {
				attempted.add(plugin);
				call(PluginLoaderEvent.LOADED, new Pair<>(plugin, loaded));
				
				if(!loaded) {
					cannotLoad.add(plugin);
				}
			}
		}
		
		PluginLoaderContext.setContext(null);
		
		if(!cannotLoad.isEmpty()) {
			call(PluginLoaderEvent.NOT_LOADED, List.copyOf(cannotLoad));
		}
	}
	
	@Override
	public final void dispose() throws Exception {
		// Dispose in reverse order, so that dependents are processed before their dependencies
		List<PluginFile> reversed = new ArrayList<>(loadedPlugins.values());
		Collections.reverse(reversed);
		
		for(PluginFile plugin : reversed) {
			try {
				dispose(plugin);
			} catch(Exception ex) {
				call(PluginLoaderEvent.ERROR_DISPOSE, new Pair<>(plugin, ex));
			}
		}
	}
	
	@Override
	public <V> void addEventListener(Event<? extends PluginLoaderEvent, V> event, Listener<V> listener) {
		eventRegistry.add(event, listener);
	}
	
	@Override
	public <V> void removeEventListener(Event<? extends PluginLoaderEvent, V> event, Listener<V> listener) {
		eventRegistry.remove(event, listener);
	}
	
	@Override
	public final Collection<PluginFile> getLoadedPlugins() {
		return Collections.unmodifiableCollection(loadedPlugins.values());
	}
	
	private static final class ClearableGrowableMemory extends GrowableMemory {
		
		@Override
		public void close() {
			// Since the buffers variable is set to null in the close method,
			// save the references so it is possible to use them afterwards
			MappedByteBuffer[] copy = Arrays.copyOf(buffers, buffers.length);
			
			// Call the underlying method to close the channel
			super.close();
			
			// Actually clear the buffers
			for(MappedByteBuffer buf : copy) {
				try {
					NIO.unmap(buf);
				} catch(Exception ex) {
					// Ignore
				}
			}
			
			copy = null;
		}
	}
	
	private static final class PluginRootClassLoader extends RootAnalyzingClassLoader {
		
		private final ZipFile file;
		
		public PluginRootClassLoader(ClassLoader loader, ZipFile file) {
			super(loader);
			this.file = file;
		}
		
		@Override
		protected byte[] bytes(String path) throws Exception {
			ZipEntry entry = file.getEntry(path);
			
			if(entry == null) {
				throw new IllegalStateException("Class not found at: " + path);
			}
			
			return file.getInputStream(entry).readAllBytes();
		}
	}
}