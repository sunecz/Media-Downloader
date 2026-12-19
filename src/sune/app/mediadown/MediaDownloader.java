package sune.app.mediadown;

import static sune.app.mediadown.gui.window.ConfigurationWindow.isOfEnumClass;
import static sune.app.mediadown.gui.window.ConfigurationWindow.isOfName;
import static sune.app.mediadown.gui.window.ConfigurationWindow.isOfTypeClass;
import static sune.app.mediadown.gui.window.ConfigurationWindow.localValueTranslator;
import static sune.app.mediadown.gui.window.ConfigurationWindow.predefineGroups;
import static sune.app.mediadown.gui.window.ConfigurationWindow.registerFormField;
import static sune.app.mediadown.gui.window.ConfigurationWindow.typeFormFieldSupplier;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.jar.JarFile;
import java.util.logging.Level;
import java.util.regex.Matcher;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javafx.scene.image.Image;
import sune.app.mediadown.authentication.CredentialsManager;
import sune.app.mediadown.authentication.UsernameCredentials;
import sune.app.mediadown.concurrent.Threads;
import sune.app.mediadown.configuration.ApplicationConfiguration;
import sune.app.mediadown.configuration.ApplicationConfigurationAccessor;
import sune.app.mediadown.configuration.Configuration;
import sune.app.mediadown.conversion.ConversionProvider;
import sune.app.mediadown.conversion.Conversions;
import sune.app.mediadown.entity.ProxyProvider;
import sune.app.mediadown.entity.ProxyProvider.Factory;
import sune.app.mediadown.event.DownloadEvent;
import sune.app.mediadown.event.LibraryEvent;
import sune.app.mediadown.event.PluginLoaderEvent;
import sune.app.mediadown.event.tracker.TrackerManager;
import sune.app.mediadown.exception.PluginDependencyException;
import sune.app.mediadown.exception.TranslatableException;
import sune.app.mediadown.exception.UncheckedException;
import sune.app.mediadown.gui.Dialog;
import sune.app.mediadown.gui.GUI.CredentialsRegistry;
import sune.app.mediadown.gui.GUI.CredentialsRegistry.CredentialsEntry;
import sune.app.mediadown.gui.Window;
import sune.app.mediadown.gui.configuration.ProxyProviderFormFieldSupplier;
import sune.app.mediadown.gui.configuration.ProxyProviderGUIRegistry;
import sune.app.mediadown.gui.form.field.PasswordField;
import sune.app.mediadown.gui.form.field.SelectLanguageField;
import sune.app.mediadown.gui.form.field.SelectMediaTitleFormatField;
import sune.app.mediadown.gui.form.field.SelectThemeField;
import sune.app.mediadown.gui.form.field.TextFieldMediaTitleFormat;
import sune.app.mediadown.gui.form.field.TranslatableSelectField.ValueTransformer;
import sune.app.mediadown.gui.util.FXUtils;
import sune.app.mediadown.gui.window.AboutWindow;
import sune.app.mediadown.gui.window.ClipboardWatcherWindow;
import sune.app.mediadown.gui.window.ConfigurationWindow;
import sune.app.mediadown.gui.window.CredentialsEditDialogWindow;
import sune.app.mediadown.gui.window.CredentialsWindow;
import sune.app.mediadown.gui.window.DownloadConfigurationWindow;
import sune.app.mediadown.gui.window.MainWindow;
import sune.app.mediadown.gui.window.MediaGetterWindow;
import sune.app.mediadown.gui.window.MediaInfoWindow;
import sune.app.mediadown.gui.window.MessageWindow;
import sune.app.mediadown.gui.window.PluginManagerWindow;
import sune.app.mediadown.gui.window.PreviewWindow;
import sune.app.mediadown.gui.window.ReportWindow;
import sune.app.mediadown.gui.window.TableWindow;
import sune.app.mediadown.language.Language;
import sune.app.mediadown.language.Translation;
import sune.app.mediadown.library.Libraries;
import sune.app.mediadown.library.Library;
import sune.app.mediadown.logging.Log;
import sune.app.mediadown.media.MediaFormat;
import sune.app.mediadown.media.MediaTitleFormat;
import sune.app.mediadown.media.MediaTitleFormats.NamedMediaTitleFormat;
import sune.app.mediadown.net.Transport;
import sune.app.mediadown.net.Transport.ProxyManager;
import sune.app.mediadown.net.Web;
import sune.app.mediadown.plugin.PluginConfiguration;
import sune.app.mediadown.plugin.PluginFile;
import sune.app.mediadown.plugin.Plugins;
import sune.app.mediadown.registry.ResourceNamedRegistry;
import sune.app.mediadown.registry.ResourceNamedRegistry.ResourceRegistryEntry;
import sune.app.mediadown.resource.ExternalResources;
import sune.app.mediadown.resource.Extractable;
import sune.app.mediadown.resource.InternalURLProtocols;
import sune.app.mediadown.resource.ResourceRegistry;
import sune.app.mediadown.theme.Theme;
import sune.app.mediadown.update.Artifact;
import sune.app.mediadown.update.ArtifactCheckEvent;
import sune.app.mediadown.update.ArtifactChecker;
import sune.app.mediadown.update.ArtifactDownloader;
import sune.app.mediadown.update.Artifacts;
import sune.app.mediadown.update.Channel;
import sune.app.mediadown.update.ComponentRegistry;
import sune.app.mediadown.update.ComponentRequirements;
import sune.app.mediadown.update.Manifest;
import sune.app.mediadown.update.PathTranslatingArtifactDownloader;
import sune.app.mediadown.update.PathTranslator;
import sune.app.mediadown.update.Version;
import sune.app.mediadown.util.CheckedConsumer;
import sune.app.mediadown.util.CheckedFunction;
import sune.app.mediadown.util.CheckedRunnable;
import sune.app.mediadown.util.MathUtils;
import sune.app.mediadown.util.NIO;
import sune.app.mediadown.util.Pair;
import sune.app.mediadown.util.Password;
import sune.app.mediadown.util.PathSystem;
import sune.app.mediadown.util.Regex;
import sune.app.mediadown.util.SelfProcess;
import sune.app.mediadown.util.Utils;
import sune.app.mediadown.util.Utils.Ignore;
import sune.app.mediadown.util.unsafe.IllegalAccessWarnings;
import sune.app.mediadown.util.unsafe.Reflection;
import sune.util.load.ModuleUtils;
import sune.util.ssdf2.SSDCollection;
import sune.util.ssdf2.SSDF;
import sune.util.ssdf2.SSDNode;
import sune.util.ssdf2.SSDObject;

public final class MediaDownloader {
	
	public static final String  TITLE   = "Media Downloader";
	public static final Version VERSION = Version.of("0.2.9-dev.27.alpha.4");
	public static final String  DATE    = "2026-12-12";
	public static final String  AUTHOR  = "Sune";
	public static final Image   ICON    = icon("app.png");
	
	private static ApplicationConfigurationWrapper configuration;
	/** @since 00.02.02 */
	private static Arguments arguments;
	/** @since 00.02.08 */
	private static Libraries libraries;
	/** @since 00.02.09 */
	private static Set<String> pluginConfigurationsToUpdate = new LinkedHashSet<>();
	/** @since 00.02.09 */
	private static Log log;
	/** @since 00.02.09 */
	private static ArtifactsCheckState artifactsCheckState;
	/** @since 00.02.09 */
	private static Version previousVersion = VERSION;
	
	private static final AtomicBoolean isDisposed = new AtomicBoolean();
	
	/** @since 00.02.09 */
	private static final InputStream resourceStream(String path) {
		return MediaDownloader.class.getResourceAsStream('/' + Common.resourcesName() + '/' + path);
	}
	
	private static final Image icon(String path) {
		return resourceStreamAction("icon/" + path, Image::new);
	}
	
	/** @since 00.02.09 */
	private static final <T> T resourceStreamAction(String path, CheckedFunction<InputStream, T> action) {
		try(InputStream s = resourceStream(path)) { return action.apply(s); }
		catch(Exception ex) { throw new UncheckedException(ex); }
	}
	
	/** @since 00.02.09 */
	private static final void resourceStreamActionVoid(String path, CheckedConsumer<InputStream> action) {
		try(InputStream s = resourceStream(path)) { action.accept(s); }
		catch(Exception ex) { throw new UncheckedException(ex); }
	}
	
	/** @since 00.02.09 */
	public static final class Common {
		
		public static final Path rootPath() { return NIO.localPath(); }
		
		public static final String oldJarName() { return "media-downloader.jar"; }
		public static final String newJarName() { return "media-downloader-new.jar"; }
		public static final String oldJreName() { return "jre"; }
		public static final String newJreName() { return "jre-new"; }
		public static final String resourcesName() { return "resources"; }
		public static final String manifestName() { return "resources/manifest.json"; }
		public static final String deletedIndexName() { return "resources/.deleted"; }
		public static final String configurationName() { return "resources/config/application.ssdf"; }
		
		public static final Path oldJarPath() { return rootPath().resolve(oldJarName()); }
		public static final Path newJarPath() { return rootPath().resolve(newJarName()); }
		public static final Path oldJrePath() { return rootPath().resolve(oldJreName()); }
		public static final Path newJrePath() { return rootPath().resolve(newJreName()); }
		public static final Path resourcesPath() { return rootPath().resolve(resourcesName()); }
		public static final Path manifestPath() { return rootPath().resolve(manifestName()); }
		public static final Path deletedIndexPath() { return rootPath().resolve(deletedIndexName()); }
		public static final Path configurationPath() { return rootPath().resolve(configurationName()); }
		
		public static final List<String> defaultComponentRegistries() {
			return (
				AppArguments.isLocalDevelopment()
					? List.of("http://127.0.0.1:8000/artifacts?%{args}s")
					: List.of("https://cr.md.sune.app/v1/artifacts?%{args}s")
			);
		}
		
		/** @since 00.02.09 */
		public static final ComponentRequirements componentRequirements() {
			// The mkvmerge provider name is also the Component Registry component of its binary
			String mkvmerge = "mkvmerge";
			
			return new ComponentRequirements()
				.optional(mkvmerge, () -> mkvmerge.equals(
					configuration.stringValue(ApplicationConfiguration.PROPERTY_CONVERSION_PROVIDER)
				));
		}
		
		public static final Set<String> defaultSkipComponents() {
			int level = AppArguments.localDevelopmentLevel();
			Set<String> components = new TreeSet<>();
			
			if(level >= AppArguments.LocalDevelopmentLevel.IDE) {
				components.addAll(Set.of(
					"application",
					"jre",
					"infomas-asl",
					"jsoup",
					"sune-memory",
					"sune-process-api",
					"sune-utils-load"
				));
			}
			
			return components;
		}
		
		public static final Channel updateChannel() {
			return configuration.updateChannel();
		}
		
		public static final List<ComponentRegistry> componentRegistries() {
			return (
				configuration.updateRegistries().stream()
					.map(ComponentRegistry::new)
					.collect(Collectors.toList())
			);
		}
	}
	
	/** @since 00.02.09 */
	private static final class ArtifactsCheckState {
		
		private final Artifacts artifacts;
		private final Manifest.ComponentChanges updatedComponents;
		private final Path root;
		private final Manifest manifest;
		
		public ArtifactsCheckState(
			Artifacts artifacts,
			Manifest.ComponentChanges updatedComponents,
			Path root,
			Manifest manifest
		) {
			this.artifacts = Objects.requireNonNull(artifacts);
			this.updatedComponents = Objects.requireNonNull(updatedComponents);
			this.root = Objects.requireNonNull(root);
			this.manifest = manifest;
		}
		
		public static final ArtifactsCheckState empty(Channel channel) {
			return new ArtifactsCheckState(
				Artifacts.empty(channel),
				Manifest.ComponentChanges.empty(),
				Common.rootPath(),
				null
			);
		}
		
		public ArtifactsCheckState withoutUpdatedComponents() {
			return new ArtifactsCheckState(
				artifacts,
				Manifest.ComponentChanges.empty(),
				root,
				manifest
			);
		}
		
		public Artifacts artifacts() { return artifacts; }
		public Manifest.ComponentChanges updatedComponents() { return updatedComponents; }
		public Path root() { return root; }
		public Manifest manifest() { return manifest; }
		public boolean isRemoteEmpty() { return artifacts.isRemoteEmpty(); }
	}
	
	/** @since 00.02.08 */
	private static interface InitializationState {
		
		public static final double PROGRESS_INDETERMINATE = -1.0;
		
		InitializationState run(Arguments args);
		default String getTitle() { return null; }
	}
	
	/** @since 00.02.00 */
	private static final class InitializationStates {
		
		public static final InitializationState FIRST_STATE = new InternalInitialization();
		private static volatile StartupWindow window;
		private static int classesCount = -1;
		
		public static final void init(int total) {
			FXUtils.init(() -> (window = new StartupWindow(TITLE, total)).show());
		}
		
		public static final void close() {
			if(window != null) {
				FXUtils.thread(() -> {
					window.close();
					window = null;
				});
			}
		}
		
		public static final void update(String text) {
			if(window != null && text != null)
				window.update(text);
		}
		
		public static final void setText(String text) {
			if(window != null)
				window.setText(text);
		}
		
		public static final void setTotal(int total) {
			if(window != null)
				window.setTotal(total);
		}
		
		public static final void setProgress(double progress) {
			if(window != null)
				window.setProgress(progress);
		}
		
		public static final void updateTotal(boolean countPlugins) {
			setTotal(count(countPlugins));
		}
		
		private static final int count(boolean countPlugins) {
			if(classesCount < 0) {
				classesCount = 0;
				for(Class<?> clazz : InitializationStates.class.getClasses()) {
					try {
						if(clazz.getMethod("getTitle").getDeclaringClass() != InitializationState.class)
							++classesCount;
					} catch(NoSuchMethodException | SecurityException ex) {
						// Ignore
					}
				}
			}
			classesCount += libraries != null ? libraries.all().size() : 0;
			classesCount += countPlugins ? Plugins.all().size() : 0;
			return classesCount;
		}
		
		private static final class InternalInitialization implements InitializationState {
			
			@Override
			public InitializationState run(Arguments args) {
				initExceptionHandlers();
				disableIllegalAccessWarnings();
				initAutoDispose();
				initInternalProtocol();
				return new InitializeDefaults();
			}
		}
		
		/** @since 00.02.09 */
		private static final class InitializeDefaults implements InitializationState {
			
			@Override
			public InitializationState run(Arguments args) {
				Ignore.callVoid(MediaDownloader::initDefaults, MediaDownloader::error);
				return new ShowStartupWindow();
			}
		}
		
		private static final class ShowStartupWindow implements InitializationState {
			
			@Override
			public InitializationState run(Arguments args) {
				int count = count(false);
				if(!AppArguments.isNoGuiEnabled() && !AppArguments.isNoStartupGuiEnabled()) {
					init(count);
				}
				return new InitializeConfiguration();
			}
		}
		
		private static final class InitializeConfiguration implements InitializationState {
			
			@Override
			public InitializationState run(Arguments args) {
				initConfiguration();
				initTransport();
				return new UpdateJRE();
			}
			
			@Override public String getTitle() { return "Initializing configuration..."; }
		}
		
		/** @since 00.02.09 */
		private static final class UpdateJRE implements InitializationState {
			
			private final void doRun(Arguments args) throws Exception {
				Path oldPath = Common.oldJrePath();
				Path newPath = Common.newJrePath();
				
				if(args.has("jre-update") && args.has("pid")) {
					long pid = Long.valueOf(args.getValue("pid"));
					
					if(pid <= 0L) {
						throw new IllegalStateException("Invalid PID");
					}
					
					// Get the parent process
					ProcessHandle handle = ProcessHandle.of(pid).orElse(null);
					
					// Check whether the old process still exists
					if(handle != null) {
						// Wait for it to finish
						setText("Waiting for process to finish...");
						handle.onExit().get();
					}
					
					// Move the directories around so that the new JRE is in the correct location
					setText("Deleting old JRE...");
					NIO.deleteDir(oldPath);
					setText("Copying new JRE...");
					NIO.copyDir(newPath, oldPath);
					
					// Launch the previous process again
					setText("Launching application using the new JRE...");
					String runCommand = args.getValue("run-command");
					runCommand = new String(Base64.getDecoder().decode(runCommand), Shared.CHARSET);
					runCommand += " --jre-update-finish";
					SelfProcess.launch(runCommand);
					
					// Exit normally
					System.exit(0);
				} else if(args.has("jre-update-finish")) {
					// Finish the whole JRE update process by deleting the temporary JRE directory
					setText("Deleting the temporary JRE directory...");
					NIO.deleteDir(newPath);
				}
			}
			
			@Override
			public InitializationState run(Arguments args) {
				try {
					doRun(args);
				} catch(Exception ex) {
					error(ex);
				}
				
				return new UpdateVersion();
			}
		}
		
		private static final class UpdateVersion implements InitializationState {
			
			private final void doRun(Arguments args) throws Exception {
				Path oldPath = Common.oldJarPath();
				Path newPath = Common.newJarPath();
				
				if(args.has("jar-update") && args.has("pid")) {
					long pid = Long.valueOf(args.getValue("pid"));
					
					if(pid <= 0L) {
						throw new IllegalStateException("Invalid PID");
					}
					
					// Get the parent process
					ProcessHandle handle = ProcessHandle.of(pid).orElse(null);
					
					// Check whether the old process still exists
					if(handle != null) {
						// Wait for it to finish
						setText("Waiting for the previous process to finish...");
						handle.onExit().get();
					}
					
					// Copy the new (current) JAR file to the required one. Go through a temporary
					// file, so that an interruption cannot leave a half-written JAR file.
					setText("Replacing the old JAR file...");
					Path tempPath = oldPath.resolveSibling(oldPath.getFileName() + ".part");
					NIO.copyFile(newPath, tempPath);
					NIO.moveForce(tempPath, oldPath);
					
					// Launch the previous process again
					setText("Launching the new version...");
					String runCommand = args.getValue("run-command");
					runCommand = new String(Base64.getDecoder().decode(runCommand), Shared.CHARSET);
					runCommand += " --jar-update-finish";
					runCommand += " --is-jar-update";
					
					String jarPreviousVersion = args.getValue("jar-previous-version");
					
					if(jarPreviousVersion != null) {
						runCommand += " --jar-previous-version '" + jarPreviousVersion + "'";
					}
					
					SelfProcess.launch(runCommand);
					
					// Exit normally
					System.exit(0);
				} else if(args.has("jar-update-finish")) {
					// Finish the whole JAR update process by deleting the new JAR version
					setText("Deleting the temporary JAR file...");
					NIO.deleteFile(newPath);
					// Since we're done relaunching the application at this point (both JRE and
					// the JAR are updated), we can just set the information to a global variable.
					previousVersion = Version.of(args.getValue("jar-previous-version"));
				}
			}
			
			@Override
			public InitializationState run(Arguments args) {
				try {
					doRun(args);
				} catch(Exception ex) {
					error(ex);
				}
				
				return new CheckArtifacts();
			}
		}
		
		/** @since 00.02.09 */
		private static final class CheckArtifacts implements InitializationState {
			
			private static final ArtifactChecker artifactChecker(Path root) {
				ArtifactChecker checker = new ArtifactChecker(root);
				
				checker.addEventListener(ArtifactCheckEvent.BEGIN, (context) -> {
					setText(String.format(
						"Checking %s...",
						context.artifact().installPath()
					));
				});
				checker.addEventListener(ArtifactCheckEvent.END, (context) -> {
					setText(String.format(
						"Checking %s... %s",
						context.artifact().installPath(),
						context.result()
					));
				});
				checker.addEventListener(ArtifactCheckEvent.ERROR, (context) -> {
					setText("Checking %s... error");
				});
				
				return checker;
			}
			
			private final void doRun(Arguments args) throws Exception {
				Channel channel = Common.updateChannel();
				List<ComponentRegistry> registries;
				
				if(!AppArguments.isUpdateEnabled()
						|| (registries = Common.componentRegistries()).isEmpty()) {
					artifactsCheckState = ArtifactsCheckState.empty(channel);
					return; // Nothing to be checked
				}
				
				Set<String> skipComponents = Common.defaultSkipComponents();
				skipComponents.addAll(Common.componentRequirements().skipped());
				Path root = Common.rootPath();
				Artifacts.Builder builder = Artifacts.builderOf(root, channel);
				Path manifestPath = Common.manifestPath();
				Manifest manifest = Manifest.ofLocal(manifestPath);
				
				builder = builder.skipArtifactFilter((a) -> skipComponents.contains(a.component()));
				builder = (
					isCheckIntegrityEnabled()
						? builder.withStrictIntegrityCheck((a) -> artifactChecker(root))
						: builder.withIntegrityCheck((a) -> artifactChecker(root))
				);
				
				Artifacts artifacts = builder.build(manifest, registries);
				Manifest.ComponentChanges changedComponents = artifacts.changedComponents();
				Manifest finalManifest = artifacts.remoteManifest();
				
				if(!configuration.isPluginsAutoUpdateCheck()) {
					Set<String> allPlugins = (
						artifacts.artifacts().stream()
							.map(Artifact::component)
							.filter((component) -> component.startsWith("plugin."))
							.collect(Collectors.toSet())
					);
					
					skipComponents.addAll(allPlugins);
				}
				
				// If the application will be updated and the user doesn't have auto-update
				// enabled, ask them. Update the application only if they accept.
				if(changedComponents.has("application")
							&& (!configuration.isAutoUpdateCheck() && !showUpdateDialog())) {
					skipComponents.add("application");
				}
				
				if(!skipComponents.isEmpty()) {
					finalManifest = finalManifest.replaceComponents(skipComponents, manifest);
				}
				
				artifactsCheckState = new ArtifactsCheckState(
					artifacts,
					changedComponents.removeAll(skipComponents),
					root,
					finalManifest
				);
			}
			
			@Override
			public InitializationState run(Arguments args) {
				try {
					doRun(args);
				} catch(Exception ex) {
					error(ex);
				}
				
				return new ProcessArtifacts();
			}
			
			@Override public String getTitle() { return "Checking artifacts..."; }
		}
		
		/** @since 00.02.09 */
		private static final class ProcessArtifacts implements InitializationState {
			
			private static final ArtifactDownloader artifactDownloader(Path root) {
				PathTranslator translator = new PathTranslator(Map.of(
					Common.oldJreName(), Common.newJreName(),
					Common.oldJarName(), Common.newJarName()
				));
				
				ArtifactDownloader downloader = new PathTranslatingArtifactDownloader(
					new TrackerManager(),
					root,
					translator
				);
				
				downloader.addEventListener(DownloadEvent.BEGIN, (context) -> {
					setText(String.format(
						"Downloading %s...",
						context.output().getFileName().toString()
					));
				});
				downloader.addEventListener(DownloadEvent.UPDATE, (context) -> {
					setText(String.format(
						"Downloading %s... %s%%",
						context.output().getFileName().toString(),
						MathUtils.round(context.trackerManager().tracker().progress() * 100.0, 2)
					));
				});
				downloader.addEventListener(DownloadEvent.END, (context) -> {
					setText(String.format(
						"Downloading %s... done",
						context.output().getFileName().toString()
					));
				});
				
				return downloader;
			}
			
			private final void doRun(Arguments args) throws Exception {
				if(artifactsCheckState.isRemoteEmpty()) return;
				
				Artifacts artifacts = artifactsCheckState.artifacts();
				Path root = artifactsCheckState.root();
				List<Manifest.ManagedPath> deletedPaths = artifacts.deletedPaths();
				
				if(!configuration.isPluginsAutoUpdateCheck()) {
					deletedPaths = (
						deletedPaths.stream()
							.filter((path) -> !path.component().startsWith("plugin."))
							.collect(Collectors.toList())
					);
				}
				
				try(ArtifactDownloader downloader = artifactDownloader(root)) {
					artifacts.download(downloader);
				}
				
				// Persist the manifest only now, otherwise a failed download would be recorded
				// as installed and never retried.
				artifactsCheckState.manifest().writeTo(Common.manifestPath());
				
				if(!deletedPaths.isEmpty()) {
					String content = (
						deletedPaths.stream()
							.map(Manifest.ManagedPath::path)
							.collect(Collectors.joining("\n"))
					);
					
					NIO.save(Common.deletedIndexPath(), content);
				}
			}
			
			@Override
			public InitializationState run(Arguments args) {
				try {
					doRun(args);
				} catch(Exception ex) {
					// Do not report components as updated when they were not
					artifactsCheckState = artifactsCheckState.withoutUpdatedComponents();
					error(ex);
				}
				
				return new CheckJRE();
			}
			
			@Override public String getTitle() { return "Processing artifacts..."; }
		}
		
		/** @since 00.02.09 */
		private static final class CheckJRE implements InitializationState {
			
			private final void doRun(Arguments args) throws Exception {
				Path oldPath = Common.oldJrePath();
				Path newPath = Common.newJrePath();
				
				if(args.has("jre-update-finish") || !NIO.exists(newPath)) {
					return;
				}
				
				// Copy all files that were not updated
				NIO.mergeDirectories(oldPath, newPath, (p, np) -> !NIO.exists(np));
				
				// Get the current run command, so that the application can be run again
				String runCommand = SelfProcess.command(args.argsList());
				runCommand = Base64.getEncoder().encodeToString(runCommand.getBytes(Shared.CHARSET));
				
				// Get Java executable in the new directory
				Path exePath = SelfProcess.exePath();
				// Check whether the current process was run in the old JRE directory
				Path parent = exePath;
				while((parent = parent.getParent()) != null && !parent.equals(oldPath));
				// If run in the old JRE directory, change the new executable path to the new JRE directory
				if(parent != null && parent.equals(oldPath)) {
					exePath = newPath.resolve(oldPath.relativize(exePath));
				}
				
				// Make sure the new executable is actually executable
				NIO.makeExecutable(exePath);
				
				// Start a new process to finish updating the JRE
				SelfProcess.launch(exePath, List.of(
					"--jre-update",
					"--pid", String.valueOf(SelfProcess.pid()),
					"--run-command", runCommand
				));
				
				// Exit normally
				System.exit(0);
			}
			
			@Override
			public InitializationState run(Arguments args) {
				try {
					doRun(args);
				} catch(Exception ex) {
					error(ex);
				}
				
				return new CheckVersion();
			}
			
			@Override public String getTitle() { return "Checking JRE..."; }
		}
		
		/** @since 00.02.09 */
		private static final class CheckVersion implements InitializationState {
			
			private static final boolean isValidApplicationJar(Path path) {
				try(JarFile jar = new JarFile(path.toFile())) {
					java.util.jar.Manifest manifest = jar.getManifest();
					return manifest != null
								&& manifest.getMainAttributes().getValue("Main-Class") != null;
				} catch(IOException ex) {
					return false;
				}
			}
			
			private final void doRun(Arguments args) throws Exception {
				Path newPath = Common.newJarPath();
				
				if(args.has("jar-update-finish") || !NIO.exists(newPath)) {
					return;
				}
				
				// A leftover invalid JAR file must not prevent the application from starting
				if(!isValidApplicationJar(newPath)) {
					NIO.deleteFile(newPath);
					return;
				}
				
				// Get the current run command, so that the application can be run again
				String runCommand = SelfProcess.command(args.argsList());
				runCommand = Base64.getEncoder().encodeToString(runCommand.getBytes(Shared.CHARSET));
				Path exePath = SelfProcess.exePath();
				
				// Start a new process to finish updating the application
				SelfProcess.launchJAR(newPath, exePath, List.of(
					"--jar-update",
					"--pid", String.valueOf(SelfProcess.pid()),
					"--run-command", runCommand,
					"--is-jar-update",
					"--jar-previous-version", VERSION.string()
				));
				
				// Exit normally
				System.exit(0);
			}
			
			@Override
			public InitializationState run(Arguments args) {
				try {
					doRun(args);
				} catch(Exception ex) {
					error(ex);
				}
				
				return new InitializeApplicationUpdateTriggers();
			}
			
			@Override public String getTitle() { return "Checking application version..."; }
		}
		
		/** @since 00.02.09 */
		private static final class InitializeApplicationUpdateTriggers implements InitializationState {
			
			@Override
			public InitializationState run(Arguments args) {
				initApplicationUpdateTriggers();
				return new RegisterLibrariesAndResources();
			}
		}
		
		private static final class RegisterLibrariesAndResources implements InitializationState {
			
			@Override
			public InitializationState run(Arguments args) {
				libraries = Libraries.create();
				registerNativeLibraries();
				registerLibraries();
				updateTotal(false);
				return new LoadLibraries();
			}
		}
		
		private static final class LoadLibraries implements InitializationState {
			
			@Override
			public InitializationState run(Arguments args) {
				List<Library> notLoaded = new LinkedList<>();
				
				libraries.addEventListener(LibraryEvent.LOADING, (library) -> {
					setText(String.format("Loading library %s...", library.name()));
				});
				
				libraries.addEventListener(LibraryEvent.LOADED, (library) -> {
					update(String.format("Loading library %s... %s", library.name(), "done"));
				});
				
				libraries.addEventListener(LibraryEvent.NOT_LOADED, (pair) -> {
					notLoaded.add(pair.a);
				});
				
				boolean success = libraries.load(ClassLoader.getSystemClassLoader());
				
				if(!success) {
					String text = String.format("Cannot load libraries (%d)", notLoaded.size());
					StringBuilder content = new StringBuilder();
					
					for(Library library : notLoaded) {
						content.append(String.format("%s (%s)\n", library.name(), library.path()));
					}
					
					Dialog.showContentError("Critical error", text, content.toString());
					System.exit(-1);
				}
				
				return new MaybeDisposeOfExternalResources();
			}
			
			@Override public String getTitle() { return "Loading libraries..."; }
		}
		
		private static final class MaybeDisposeOfExternalResources implements InitializationState {
			
			@Override
			public InitializationState run(Arguments args) {
				if(AppArguments.isDebugEnabled()) {
					disposeExternalResources();
				}
				return new InitializeInternalResources();
			}
		}
		
		private static final class InitializeInternalResources implements InitializationState {
			
			@Override
			public InitializationState run(Arguments args) {
				InternalResources.initializeDefaults();
				InternalResources.ensure();
				return new LoadExternalResources();
			}
			
			@Override public String getTitle() { return "Initializing internal resources..."; }
		}
		
		private static final class LoadExternalResources implements InitializationState {
			
			@Override
			public InitializationState run(Arguments args) {
				loadExternalResources();
				return new CheckExternalResources();
			}
			
			@Override public String getTitle() { return "Initializing external resources..."; }
		}
		
		private static final class CheckExternalResources implements InitializationState {
			
			@Override
			public InitializationState run(Arguments args) {
				checkExternalResources();
				addAutomaticLanguage();
				return new CleanUpDeletedPaths();
			}
			
			@Override public String getTitle() { return "Checking external resources..."; }
		}
		
		private static final class CleanUpDeletedPaths implements InitializationState {
			
			private final void doRun(Arguments args) throws Exception {
				Path indexPath = Common.deletedIndexPath();
				
				if(!NIO.isRegularFile(indexPath)) {
					return; // Nothing to do
				}
				
				Set<Path> dirsToCheck = new TreeSet<>(Comparator.reverseOrder());
				Path root = NIO.localPath().toAbsolutePath().normalize();
				
				for(String line : Files.readAllLines(indexPath)) {
					Path path = NIO.localPath(line).normalize();
					
					if(!path.startsWith(root) || path.equals(root)) {
						continue;
					}
					
					try {
						Files.deleteIfExists(path);
						dirsToCheck.add(path.getParent());
					} catch(IOException ex) {
						// Ignore for now
					}
				}
				
				for(Path dir : dirsToCheck) {
					while(dir.startsWith(root) && !dir.equals(root)) {
						try {
							if(!Files.isDirectory(dir)) {
								break;
							}
							
							Files.delete(dir);
						} catch(DirectoryNotEmptyException ex) {
							break;
						}
						
						dir = dir.getParent();
					}
				}
				
				NIO.delete(indexPath);
			}
			
			@Override
			public InitializationState run(Arguments args) {
				try {
					doRun(args);
				} catch(Exception ex) {
					error(ex);
				}
				
				return new UpdateResources();
			}
		}
		
		private static final class UpdateResources implements InitializationState {
			
			@Override
			public InitializationState run(Arguments args) {
				updateOutdatedResources();
				updateResourcesIfVersionChanged();
				return new InitializeGUIDefaults();
			}
		}
		
		/** @since 00.02.09 */
		private static final class InitializeGUIDefaults implements InitializationState {
			
			private final void doRun(Arguments args) throws Exception {
				if(AppArguments.isNoGuiEnabled()) {
					return; // Nothing to do
				}
				
				initGUIDefaults();
			}
			
			@Override
			public InitializationState run(Arguments args) {
				try {
					doRun(args);
				} catch(Exception ex) {
					error(ex);
				}
				
				return new RegisterWindows();
			}
		}
		
		private static final class RegisterWindows implements InitializationState {
			
			@Override
			public InitializationState run(Arguments args) {
				if(FXUtils.isInitialized())
					GUI.registerWindows();
				return new InitializeDefaultPlugins();
			}
			
			@Override public String getTitle() { return "Registering windows..."; }
		}
		
		private static final class InitializeDefaultPlugins implements InitializationState {
			
			@Override
			public InitializationState run(Arguments args) {
				try {
					initDefaultPlugins();
				} catch(Exception ex) {
					error(ex);
				}
				
				return new InitializePlugins();
			}
			
			@Override public String getTitle() { return "Initializing default plugins..."; }
		}
		
		private static final class InitializePlugins implements InitializationState {
			
			@Override
			public InitializationState run(Arguments args) {
				setProgress(PROGRESS_INDETERMINATE);
				registerPlugins();
				updateTotal(true);
				
				Map<PluginFile, Exception> errors = new HashMap<>();
				
				Plugins.addEventListener(PluginLoaderEvent.LOADING, (plugin) -> {
					setText("Loading plugin " + plugin.getPlugin().instance().name() + "...");
				});
				
				Plugins.addEventListener(PluginLoaderEvent.LOADED, (pair) -> {
					update("Loading plugin " + pair.a.getPlugin().instance().name() + "... " + (pair.b ? "done" : "error"));
				});
				
				// Collect the errors and show them all at once, after all plugins have been processed
				Plugins.addEventListener(PluginLoaderEvent.ERROR_LOAD, (pair) -> {
					errors.put(pair.a, pair.b);
				});
				
				Plugins.addEventListener(PluginLoaderEvent.NOT_LOADED, (plugins) -> {
					String text = "Cannot load plugins (" + plugins.size() + ")";
					StringBuilder summary = new StringBuilder();
					StringBuilder details = new StringBuilder();
					
					for(PluginFile plugin : plugins) {
						String name = plugin.getPlugin().instance().name();
						Exception exception = errors.get(plugin);
						
						summary.append(name);
						summary.append(" (");
						summary.append(plugin.getPath());
						summary.append(")\n\t");
						summary.append(pluginErrorReason(exception));
						summary.append("\n");
						
						// Unresolved dependencies are self-explanatory, a stack trace would be just noise
						if(exception != null && !(exception instanceof PluginDependencyException)) {
							details.append("\n--- ").append(name).append(" ---\n");
							details.append(Utils.throwableToString(exception));
						}
					}
					
					errorWithContent(text, summary.append(details).toString());
				});
				
				Plugins.addEventListener(PluginLoaderEvent.ERROR_DISPOSE, (pair) -> {
					String message = String.format("Cannot dispose plugin: %s", pair.a.getPlugin().instance().name());
					error(new IllegalStateException(message, pair.b));
				});
				
				Ignore.callVoid(Plugins::loadAll, MediaDownloader::error);
				return new FinalizeConfiguration();
			}
			
			/** @since 00.02.09 */
			private static final String pluginErrorReason(Exception exception) {
				// Plugins that fail without an exception are skipped because their file is missing
				if(exception == null) {
					return "The plugin file does not exist";
				}
				
				String message = exception.getMessage();
				return message != null ? message : exception.getClass().getName();
			}
			
			@Override public String getTitle() { return "Initializing plugins..."; }
		}
		
		private static final class FinalizeConfiguration implements InitializationState {
			
			@Override
			public InitializationState run(Arguments args) {
				finalizeConfiguration();
				return new Finalization();
			}
		}
		
		/** @since 00.02.07 */
		private static final class Finalization implements InitializationState {
			
			@Override
			public InitializationState run(Arguments args) {
				Set<Configuration> configurations = null;
				
				// Run the plugin update triggers here so that the plugins themselves have an opportunity
				// to register their own plugin update triggers.
				UpdateTriggers.OfPlugin.run();
				
				if(!VERSION.equals(previousVersion)) {
					UpdateTriggers.OfApplication.run(
						UpdateTriggers.OfApplication.Stage.AFTER_CONFIGURATION_FINALIZATION
					);
					
					configurations = new LinkedHashSet<>();
					configurations.add(configuration());
				}
				
				if(!pluginConfigurationsToUpdate.isEmpty()) {
					if(configurations == null) {
						configurations = new LinkedHashSet<>();
					}
					
					Plugins.allLoaded().stream()
						.filter((p) -> pluginConfigurationsToUpdate.contains(p.getPlugin().instance().name()))
						.map(PluginFile::getConfiguration)
						.filter(Objects::nonNull)
						.filter(Predicate.not(PluginConfiguration::isEmpty))
						.forEachOrdered(configurations::add);
					
					pluginConfigurationsToUpdate = null; // Clean up
				}
				
				// To prevent some issues, re-save all updated configurations to force
				// all properties to be revalidated.
				saveConfigurations(configurations);
				
				return new MaybeExitEarly();
			}
		}
		
		/** @since 00.02.08 */
		private static final class MaybeExitEarly implements InitializationState {
			
			@Override
			public InitializationState run(Arguments args) {
				if(AppArguments.isOnlyInitializationEnabled()) {
					System.exit(0);
				}
				
				return new MaybeRunStandalonePlugin();
			}
		}
		
		/** @since 00.02.02 */
		private static final class MaybeRunStandalonePlugin implements InitializationState {
			
			@Override
			public InitializationState run(Arguments args) {
				String pluginName, className;
				if((pluginName = args.getValue("plugin")) != null
						&& (className = args.getValue("class")) != null) {
					// Check whether the plugin was successfully loaded
					if(Plugins.allLoaded().stream()
							.filter((p) -> p.getPlugin().instance().name().equals(pluginName))
							.findFirst().isPresent()) {
						// Check whether the class actually exists
						Class<?> clazz = Reflection.getClass(className);
						if(clazz != null) {
							// Call the main method in that class
							try {
								Method method = Reflection.getMethod(clazz, "run", String[].class);
								Reflection.invokeMethod(method, null, new Object[] { args.args() });
							} catch(Exception ex) {
								// Just print exception and exit
								ex.printStackTrace();
								System.exit(255);
							}
						}
					}
					return null; // Do not continue
				}
				return new InitializationDone();
			}
		}
		
		private static final class InitializationDone implements InitializationState {
			
			@Override
			public InitializationState run(Arguments args) {
				if(AppArguments.isNoGuiEnabled()) {
					return null; // Nothing to show
				}
				
				FXUtils.thread(() -> {
					window(MainWindow.NAME).show();
					close();
					FXUtils.refreshExceptionWindow();
				});
				
				return null;
			}
			
			@Override public String getTitle() { return "Initialization done"; }
		}
	}
	
	public static final void initialize(String[] args) {
		arguments = Arguments.parse(args);
		log = Log.initialize("Media-Downloader", "application.log", Level.ALL);
		for(InitializationState state = InitializationStates.FIRST_STATE;
				state != null;
				state = state.run(arguments)) {
			InitializationStates.update(state.getTitle());
		}
	}
	
	/** @since 00.02.02 */
	public static final Arguments arguments() {
		return arguments;
	}
	
	/** @since 00.02.09 */
	public static final Log log() {
		return log;
	}
	
	/** @since 00.02.08 */
	public static final class AppArguments {
		
		private static final Regex REGEX_LIST_SEPARATOR = Regex.of("\\s*,\\s*");
		
		private AppArguments() {
		}
		
		public static final boolean isDebugEnabled() {
			return arguments.booleanValue("debug");
		}
		
		public static final boolean isUpdateEnabled() {
			return !arguments.booleanValue("no-update");
		}
		
		public static final boolean isOnlyInitializationEnabled() {
			return arguments.booleanValue("only-init");
		}
		
		/** @since 00.02.09 */
		public static final boolean isNoStartupGuiEnabled() {
			return arguments.booleanValue("no-startup-gui");
		}
		
		/** @since 00.02.09 */
		public static final boolean isNoGuiEnabled() {
			return arguments.booleanValue("no-gui");
		}
		
		/** @since 00.02.09 */
		public static final List<String> onlyPlugins() {
			String raw = arguments.stringValue("only-plugins");
			
			if(raw == null) {
				return null; // Return null, otherwise indistinguishable from actual empty list
			}
			
			return REGEX_LIST_SEPARATOR.splitAsStream(raw)
						.map(String::trim)
						.filter(Predicate.not(String::isEmpty))
						.collect(Collectors.toList());
		}
		
		/** @since 00.02.09 */
		public static final int localDevelopmentLevel() {
			String level = arguments.stringValue("dev-level");
			try { return LocalDevelopmentLevel.of(Integer.parseInt(level)); }
			catch(NumberFormatException ex) { /* Ignore */ }
			return LocalDevelopmentLevel.of(level);
		}
		
		/** @since 00.02.09 */
		public static final boolean isLocalDevelopment() {
			return localDevelopmentLevel() > LocalDevelopmentLevel.NONE;
		}
		
		/** @since 00.02.09 */
		public static final class LocalDevelopmentLevel {
			
			public static final int NONE = 0;
			public static final int NORMAL = 1;
			public static final int IDE = 2;
			
			private LocalDevelopmentLevel() { throw new AssertionError("No instances"); }
			
			public static final int of(int value) {
				switch(value) {
					case NORMAL: return NORMAL;
					case IDE:    return IDE;
					default:     return NONE;
				}
			}
			
			public static final int of(String value) {
				if(value == null) {
					return NONE;
				}
				
				switch(value.toUpperCase()) {
					case "NORMAL": return NORMAL;
					case "IDE":    return IDE;
					default:       return NONE;
				}
			}
		}
	}
	
	/** @since 00.02.09 */
	private static final boolean showUpdateDialog() {
		if(AppArguments.isNoGuiEnabled()) {
			return false; // Cannot ask
		}
		
		return FXUtils.fxTaskValue(() -> {
			Translation tr = translation().getTranslation("dialogs.update_available");
			return Dialog.showPrompt(tr.getSingle("title"), tr.getSingle("text"));
		});
	}
	
	private static final void initExceptionHandlers() {
		Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> error(throwable));
		FXUtils.setExceptionHandler((throwable) -> error(throwable));
	}
	
	private static final void disableIllegalAccessWarnings() {
		IllegalAccessWarnings.tryDisable();
	}
	
	private static final void initAutoDispose() {
		Runtime.getRuntime().addShutdownHook(Threads.newThreadUnmanaged(MediaDownloader::dispose));
	}
	
	/** @since 00.02.09 */
	private static final void initInternalProtocol() {
		InternalURLProtocols.register(InternalProtocol.PROTOCOL_NAME, new InternalProtocol());
	}
	
	/** @since 00.02.09 */
	private static final class InternalProtocol extends URLStreamHandler {
		
		private static final String PROTOCOL_NAME = "internal";
		
		private InternalProtocol() {
		}
		
		@Override
		protected URLConnection openConnection(URL url) throws IOException {
			return new Connection(url);
		}
		
		private static final class Connection extends URLConnection {
			
			protected Connection(URL url) {
				super(checkUrl(url));
			}
			
			private static final URL checkUrl(URL url) {
				if(!url.getProtocol().equalsIgnoreCase(PROTOCOL_NAME)) {
					throw new IllegalArgumentException("Invalid protocol");
				}
				
				return url;
			}
			
			@Override
			public void connect() throws IOException {
				// Nothing to do
			}
			
			@Override
			public InputStream getInputStream() throws IOException {
				String path = url.getPath(); // Leave the path as is
				return InternalProtocol.class.getResourceAsStream(path);
			}
		}
	}
	
	/** @since 00.02.07 */
	private static final void addLibrary(Path path, String name) {
		libraries.add(path, name);
	}
	
	private static final void registerNativeLibraries() {
		// No libraries
	}
	
	private static final void registerLibraries() {
		Path path = Path.of(PathSystem.getFullPath("lib/"));
		addLibrary(path.resolve("infomas-asl.jar"),      "infomas.asl");
		addLibrary(path.resolve("sune-memory.jar"),      "sune.memory");
		addLibrary(path.resolve("sune-process-api.jar"), "sune.api.process");
		addLibrary(path.resolve("jsoup.jar"),            "org.jsoup");
		// Define modules for builtin libraries so that plugins can use them
		ClassLoader classLoader = ClassLoader.getSystemClassLoader();
		ModuleUtils.defineDummyModule("sune.app.mediadown", classLoader);
		ModuleUtils.defineDummyModule("sune.util.load", classLoader);
		ModuleUtils.defineDummyModule("ssdf2", classLoader);
	}
	
	private static final void initConfiguration() {
		Path path = Common.configurationPath();
		Ignore.callVoid(() -> NIO.createDir(path.getParent()), MediaDownloader::error);
		
		SSDCollection data = (
			NIO.isRegularFile(path)
				? SSDF.read(path.toFile())
				: SSDCollection.empty()
		);
		
		// Load the configuration
		configuration = new ApplicationConfigurationWrapper(path);
		configuration.loadData(data);
		
		// Set configuration-dependant values early
		Web.defaultConnectTimeout(Duration.ofMillis(configuration.requestConnectTimeout()));
		Web.defaultReadTimeout(Duration.ofMillis(configuration.requestReadTimeout()));
		Web.fallbackToDefaultClient(configuration.proxyAllowFallback());
		Transport.maxProxyParallelism(configuration.proxyParallelism());
	}
	
	/** @since 00.02.09 */
	private static final void initApplicationUpdateTriggers() {
		if(!VERSION.equals(previousVersion)) {
			UpdateTriggers.OfApplication.init(previousVersion, VERSION);
			addApplicationUpdateTriggers();
			UpdateTriggers.OfApplication.run(UpdateTriggers.OfApplication.Stage.EARLY);
		}
	}
	
	private static final class ResourcesUpdater {
		
		private static final Set<String> keepFiles = Set.of(
			"messages.ssdf",
			"cm.store",
			"crd.store",
			Path.of(Common.manifestName()).getFileName().toString(),
			Path.of(Common.deletedIndexName()).getFileName().toString()
		);
		
		public static final void configuration(Version previousVersion) {
			Path configPath = Common.configurationPath();
			Path configDir  = configPath.getParent();
			
			if(!NIO.exists(configDir)
					&& !Ignore.callAndCheck(() -> NIO.createDir(configDir), MediaDownloader::error)) {
				return;
			}
			
			// Move the application configuration file if it exists on the old path
			Path configPathOld = Common.resourcesPath().resolve("configuration.ssdf");
			if(NIO.exists(configPathOld)) {
				try {
					if(!NIO.exists(configPath)) NIO.move  (configPathOld, configPath);
					else                        NIO.delete(configPathOld);
				} catch(IOException ex) {
					error(ex);
				}
			}
			
			// Update content of the application configuration
			try {
				ApplicationConfiguration current = configuration;
				Configuration.Writer writer = current.writer();
				
				// Fix the theme, if needed
				String themeName = current.stringValue(ApplicationConfiguration.PROPERTY_THEME);
				if(themeName == null || themeName.equalsIgnoreCase("default")) {
					writer.set(ApplicationConfiguration.PROPERTY_THEME, Theme.ofDefault().name());
				}
				
				// Unknown previous version must not reset the user's configuration setting
				if(previousVersion != Version.UNKNOWN
						&& previousVersion.compareTo(Version.of("0.2.7-dev.10")) <= 0) {
					// Uncheck resources integrity checking
					writer.set(ApplicationConfiguration.PROPERTY_CHECK_RESOURCES_INTEGRITY, false);
				}
				
				if(previousVersion.compareTo(Version.of("0.2.9-dev.1")) >= 0
						&& previousVersion.compareTo(Version.of("0.2.9")) <= 0) {
					// Set DEV channel as the update channel for old pre-release versions
					writer.set(ApplicationConfiguration.PROPERTY_UPDATE_CHANNEL, Channel.DEV.name());
				}
				
				// Raw save, as plugin-registered types are not known yet. Persisted now since this step is not repeated.
				writer.save(configPath);
			} catch(IOException ex) {
				error(ex);
			}
		}
		
		private static final Language language(Language current, boolean force) {
			InputStream s = resourceStream("language/" + current.name() + ".ssdf");
			if(s == null) return null; // Language does not exist internally
			
			try(InputStream stream = s) {
				Path pathLanguage = Common.resourcesPath().resolve(current.path());
				Language internal = Language.from(current.path(), stream);
				
				// Check whether the internal version is higher than the current one
				if(force || internal.version().compareTo(current.version()) > 0) {
					// If so, replace the whole content, do not merge the files
					NIO.save(pathLanguage, internal.translation().getData().toString());
					return internal;
				} else {
					// Otherwise add missing fields from the internal to the current language
					Merger.ssdf(current.translation().getData(), internal.translation().getData());
					// Save the updated language file
					NIO.save(pathLanguage, current.translation().getData().toString());
				}
			} catch(IOException ex) {
				error(ex);
			}
			
			return null;
		}
		
		public static final void languages(boolean force) {
			ResourceRegistry.languages.values().forEach((l) -> ResourcesUpdater.language(l, force));
		}
		
		/** @since 00.02.07 */
		private static final boolean hasInternalVersion(Theme current) {
			try {
				Theme internal = Theme.Reader.readInternal(
					"theme/" + current.name(),
					MediaDownloader::resourceStream
				);
				
				return internal.version() != Version.UNKNOWN;
			} catch(Exception ex) {
				// Ignore, e.g. an external-only theme has no internal counterpart
			}
			
			return false;
		}
		
		private static final Theme theme(Theme current, boolean force) {
			// Only internal themes can be automatically fixed since reference files
			// are available internally and can be re-extracted.
			if(!hasInternalVersion(current)) return null;
			
			try {
				Path pathTheme = current.externalPath();
				Theme internal = Theme.Reader.readInternal(
					"theme/" + current.name(),
					MediaDownloader::resourceStream
				);
				
				// Check whether the internal version is higher than the current one
				if(force || internal.version().compareTo(current.version()) > 0) {
					// If so, first delete all the theme files
					NIO.deleteDir(pathTheme);
					// Then just extract the theme files again
					internal.extract(pathTheme.getParent(), MediaDownloader::resourceStream);
					return Theme.Reader.readExternal(pathTheme);
				}
			} catch(Exception ex) {
				error(ex);
			}
			
			return null;
		}
		
		public static final void themes(boolean force) {
			ResourceRegistry.themes.values().forEach((t) -> ResourcesUpdater.theme(t, force));
		}
		
		/** @since 00.02.09 */
		private static final <T> void updateOutdated(
			ResourceNamedRegistry<T> registry,
			Map<String, Version> versions,
			Function<T, String> getName,
			Function<T, Version> getVersion,
			Function<T, T> getReplacement
		) {
			for(T current : registry.values()) {
				String name = getName.apply(current);
				Version internalVersion = versions.get(name);
				
				if(internalVersion == null
						|| internalVersion.compareTo(getVersion.apply(current)) <= 0) {
					continue;
				}
				
				T replacement = getReplacement.apply(current);
				
				if(replacement != null) {
					registry.unregister(name);
					registry.registerValue(name, replacement);
					
				}
			}
		}
		
		public static final void plugins() {
			// Do nothing for now
		}
		
		public static final void binary() {
			// Do nothing for now
		}
		
		/** @since 00.02.05 */
		public static final void messages(Version previousVersion) {
			// 00.02.04 -> 00.02.05: Messages format update (V0 -> V1)
			if(previousVersion.compareTo(Version.of("0.2.4")) <= 0) {
				// Do not bother with conversion and just remove the messages.ssdf file
				Ignore.callVoid(() -> NIO.deleteFile(Common.resourcesPath().resolve("messages.ssdf")),
				                MediaDownloader::error);
			}
		}
		
		public static final void clean(Version previousVersion) {
			Path dir = Common.resourcesPath();
			
			// Delete the old plugins directory
			Ignore.callVoid(() -> NIO.deleteDir(dir.resolve("plugins")), MediaDownloader::error);
			
			// Delete the old default theme
			Ignore.callVoid(() -> NIO.deleteDir(dir.resolve("theme/default")), MediaDownloader::error);
			
			// Delete libraries that are not used anymore (are now built-in)
			if(previousVersion.compareTo(Version.of("0.2.7-dev.10")) <= 0) {
				// Delete the libraries ONLY if run from the JAR file (not from a development environment)
				if(SelfProcess.inJAR()) {
					Ignore.callVoid(() -> NIO.deleteFile(NIO.localPath("lib/ssdf2.jar")),
					                MediaDownloader::error);
				}
			}
			
			// Delete non-standard files
			try {
				for(Path file : Utils.iterable(Files.list(dir).iterator())) {
					if(!NIO.isRegularFile(file)
							|| keepFiles.contains(file.getFileName().toString()))
						continue;
					
					Ignore.callVoid(() -> NIO.deleteFile(file), MediaDownloader::error);
				}
			} catch(Exception ex) {
				error(ex);
			}
			
			// Delete empty directories
			try {
				for(Path file : Utils.iterable(Files.list(dir).iterator())) {
					if(!NIO.isDirectory(file) || !NIO.isEmptyDirectory(file))
						continue;
					
					Ignore.callVoid(() -> NIO.deleteFile(file), MediaDownloader::error);
				}
			} catch(Exception ex) {
				error(ex);
			}
		}
		
		protected static final class Merger {
			
			public static final boolean ssdf(SSDCollection dst, SSDCollection src) {
				boolean changed = false;
				Deque<Pair<SSDCollection, SSDCollection>> stack = new LinkedList<>();
				stack.push(new Pair<>(dst, src));
				
				while(!stack.isEmpty()) {
					Pair<SSDCollection, SSDCollection> pair = stack.pop();
					
					for(SSDNode node : pair.b) {
						String name = node.getName();
						
						if(!pair.a.hasDirect(name)) {
							changed = true; // Data changed
							
							if(node.isCollection()) pair.a.set(name, (SSDCollection) node);
							else                    pair.a.set(name, (SSDObject) node);
						} else if(node.isCollection()) {
							stack.push(new Pair<>((SSDCollection) node, pair.a.getDirectCollection(name)));
						}
					}
				}
				
				return changed;
			}
		}
	}
	
	/** @since 00.02.07 */
	public static final void updateResources() {
		updateResourcesDirectory(VERSION, true);
		
		// To prevent some issues delete the versions.ssdf file so that
		// all resources will have to be checked on the next start up.
		Ignore.callVoid(() -> NIO.deleteFile(Common.resourcesPath().resolve("versions.ssdf")),
		                MediaDownloader::error);
		
		// To prevent some issues, re-save all registered configurations
		// to force all properties to be revalidated.
		saveConfigurations(allConfigurations());
	}
	
	/** @since 00.02.09 */
	private static final Set<Configuration> allConfigurations() {
		return Stream.concat(
			Stream.of(configuration()),
			Plugins.allLoaded().stream()
				.map(PluginFile::getConfiguration)
				.filter(Objects::nonNull)
				.filter(Predicate.not(PluginConfiguration::isEmpty))
		).collect(Collectors.toUnmodifiableSet());
	}
	
	/** @since 00.02.09 */
	private static final void saveConfigurations(Set<Configuration> configurations) {
		if(configurations == null || configurations.isEmpty()) {
			return; // Nothing to do
		}
		
		Path configDir = Common.resourcesPath().resolve("config");
		configurations.stream().forEach(
			(c) -> Ignore.callVoid(
				() -> c.writer().save(configDir.resolve(c.name() + ".ssdf")),
				MediaDownloader::error
			)
		);
	}
	
	private static final void updateResourcesDirectory(Version previousVersion, boolean force) {
		ResourcesUpdater.configuration(previousVersion);
		ResourcesUpdater.languages(force);
		ResourcesUpdater.themes(force);
		ResourcesUpdater.plugins();
		ResourcesUpdater.binary();
		ResourcesUpdater.messages(previousVersion);
		ResourcesUpdater.clean(previousVersion);
	}
	
	/** @since 00.02.09 */
	private static final void finalizeConfiguration() {
		configuration.build();
		
		// Save the configuration
		Ignore.callVoid(
			() -> configuration.writer().save(Common.configurationPath()),
			MediaDownloader::error
		);
	}
	
	/** @since 00.02.09 */
	private static final void updateOutdatedResources() {
		ResourcesUpdater.updateOutdated(
			ResourceRegistry.languages,
			InternalResources.languageVersions,
			Language::name,
			Language::version,
			(c) -> ResourcesUpdater.language(c, true)
		);
		
		ResourcesUpdater.updateOutdated(
			ResourceRegistry.themes,
			InternalResources.themeVersions,
			Theme::name,
			Theme::version,
			(c) -> ResourcesUpdater.theme(c, true)
		);
	}
	
	/** @since 00.02.09 */
	private static final void updateResourcesIfVersionChanged() {
		if(!VERSION.equals(previousVersion)) {
			// Automatically (i.e. without a prompt) update the resources directory
			updateResourcesDirectory(previousVersion, false);
		}
	}
	
	/** @since 00.02.09 */
	private static final void addApplicationUpdateTriggers() {
		// Update computeStreamSize to the new default value
		UpdateTriggers.OfApplication.add(
			UpdateTriggers.OfApplication.Stage.EARLY,
			Version.ZERO,
			Version.of("0.2.9-dev.18"),
			() -> {
				Configuration.BooleanConfigurationProperty.Builder property
					= (Configuration.BooleanConfigurationProperty.Builder) configuration.builder.getProperty("computeStreamSize");
				
				@SuppressWarnings("unused") // Silence incorrect warning
				final boolean oldDefaultValue = true;
				final boolean newDefaultValue = property.defaultValue();
				boolean currentValue = configuration.computeStreamSize();
				
				if(currentValue == oldDefaultValue) {
					configuration.writer().set(ApplicationConfiguration.PROPERTY_COMPUTE_STREAM_SIZE, newDefaultValue);
				}
			}
		);
		
		// Remove files of the old update system
		UpdateTriggers.OfApplication.add(
			UpdateTriggers.OfApplication.Stage.EARLY,
			Version.ZERO,
			Version.of("0.2.9-dev.27"),
			() -> {
				NIO.deleteFile(NIO.localPath("resources/versions.ssdf"));
			}
		);

		// The FFmpeg component does not ship FFprobe anymore
		UpdateTriggers.OfApplication.add(
			UpdateTriggers.OfApplication.Stage.EARLY,
			Version.ZERO,
			Version.of("0.2.9-dev.27.alpha.5"),
			() -> {
				NIO.deleteFile(NIO.localPath("resources/binary/ffprobe"));
				NIO.deleteFile(NIO.localPath("resources/binary/ffprobe.exe"));
			}
		);
	}
	
	/** @since 00.02.09 */
	public static abstract class UpdateTriggers {
		
		protected final List<Trigger> triggers = new ArrayList<>();
		protected Version oldVersion;
		protected Version newVersion;
		
		protected UpdateTriggers() {
		}
		
		protected static final boolean intersect(Version aStart, Version aEnd, Version bStart, Version bEnd) {
			return bStart.compareTo(aEnd) <= 0 && bEnd.compareTo(aStart) >= 0;
		}
		
		protected void initVersions(Version oldVersion, Version newVersion) {
			this.oldVersion = Objects.requireNonNull(oldVersion);
			this.newVersion = Objects.requireNonNull(newVersion);
		}
		
		protected void addTrigger(Trigger trigger) {
			triggers.add(Objects.requireNonNull(trigger));
		}
		
		protected abstract boolean canRun(Trigger trigger);
		
		protected void runTriggers() {
			if(oldVersion == null || newVersion == null) {
				throw new IllegalArgumentException();
			}
			
			for(Trigger trigger : triggers) {
				if(!canRun(trigger)) {
					continue; // Do not run
				}
				
				try {
					trigger.run();
				} catch(Exception ex) {
					// Do not interrupt other triggers
					error(ex);
				}
			}
		}
		
		public static final class OfApplication extends UpdateTriggers {
			
			private static final OfApplication instance = new OfApplication();
			
			private Stage stage;
			
			private OfApplication() {
			}
			
			protected static final void init(Version oldVersion, Version newVersion) {
				instance.initVersions(oldVersion, newVersion);
			}
			
			protected static final void add(Stage stage, Version minVersion, Version maxVersion, CheckedRunnable action) {
				instance.addTrigger(new ApplicationTrigger(action, minVersion, maxVersion, stage));
			}
			
			protected static final void run(Stage stage) {
				instance.runTriggers(stage);
			}
			
			public static final void add(Version minVersion, Version maxVersion, CheckedRunnable action) {
				add(Stage.AFTER_CONFIGURATION_FINALIZATION, minVersion, maxVersion, action);
			}
			
			@Override
			protected final boolean canRun(Trigger trigger) {
				return ((ApplicationTrigger) trigger).stage() == stage
							&& intersect(oldVersion, newVersion, trigger.minVersion(), trigger.maxVersion());
			}
			
			protected final void runTriggers(Stage stage) {
				if(stage == null) {
					throw new IllegalArgumentException();
				}
				
				this.stage = stage;
				super.runTriggers();
			}
			
			protected static enum Stage {
				
				EARLY, AFTER_CONFIGURATION_FINALIZATION;
			}
			
			protected static final class ApplicationTrigger extends Trigger {
				
				private final Stage stage;
				
				private ApplicationTrigger(CheckedRunnable action, Version minVersion, Version maxVersion, Stage stage) {
					super(action, minVersion, maxVersion);
					this.stage = Objects.requireNonNull(stage);
				}
				
				public Stage stage() { return stage; }
			}
		}
		
		public static final class OfPlugin extends UpdateTriggers {
			
			private static final OfPlugin instance = new OfPlugin();
			private static final Map<String, Pair<Version, Version>> updates = new HashMap<>();
			
			private String pluginName;
			
			private OfPlugin() {
			}
			
			protected static final void run() {
				for(Entry<String, Pair<Version, Version>> update : updates.entrySet()) {
					String pluginName = update.getKey();
					Pair<Version, Version> value = update.getValue();
					Version oldVersion = value.a;
					Version newVersion = value.b;
					instance.initVersions(oldVersion, newVersion);
					instance.pluginName = pluginName;
					instance.runTriggers();
				}
			}
			
			protected static final void addUpdate(String pluginName, Version oldVersion, Version newVersion) {
				updates.put(pluginName, new Pair<>(oldVersion, newVersion));
			}
			
			public static final void add(String pluginName, Version minVersion, Version maxVersion, CheckedRunnable action) {
				instance.addTrigger(new PluginTrigger(action, minVersion, maxVersion, pluginName));
			}
			
			@Override
			protected final boolean canRun(Trigger trigger) {
				return ((PluginTrigger) trigger).pluginName().equals(pluginName)
							&& intersect(oldVersion, newVersion, trigger.minVersion(), trigger.maxVersion());
			}
			
			protected static final class PluginTrigger extends Trigger {
				
				private final String pluginName;
				
				private PluginTrigger(CheckedRunnable action, Version minVersion, Version maxVersion, String pluginName) {
					super(action, minVersion, maxVersion);
					this.pluginName = Objects.requireNonNull(pluginName);
				}
				
				public String pluginName() { return pluginName; }
			}
		}
		
		protected static class Trigger {
			
			protected final CheckedRunnable action;
			protected final Version minVersion;
			protected final Version maxVersion;
			
			protected Trigger(CheckedRunnable action, Version minVersion, Version maxVersion) {
				this.action = Objects.requireNonNull(action);
				this.minVersion = Objects.requireNonNull(minVersion);
				this.maxVersion = Objects.requireNonNull(maxVersion);
			}
			
			public void run() throws Exception { action.run(); }
			public Version minVersion() { return minVersion; }
			public Version maxVersion() { return maxVersion; }
		}
	}
	
	/** @since 00.02.09 */
	private static final Throwable maybeUnwrapThrowableForView(Throwable throwable) {
		if(throwable instanceof ExecutionException) {
			throwable = ((ExecutionException) throwable).getCause();
		}
		
		return throwable;
	}
	
	public static final void error(Throwable throwable) {
		if(throwable == null) {
			return; // Do nothing
		}
		
		throwable = maybeUnwrapThrowableForView(throwable);
		log.error(throwable, "An error occurred");
		
		if(FXUtils.isInitialized()) {
			// Display TranslatableException differently
			if(throwable instanceof TranslatableException) {
				TranslatableException exception = (TranslatableException) throwable;
				String title = "Error";
				String text = translation().getSingle(exception.translationPath());
				
				Throwable cause;
				if((cause = exception.getCause()) != null) {
					String content = Utils.throwableToString(cause);
					Dialog.showContentError(title, text, content);
				} else {
					Dialog.showError(title, text);
				}
			} else {
				FXUtils.showExceptionWindow(throwable);
			}
		} else {
			// FX not available, print to stderr
			throwable.printStackTrace();
		}
	}
	
	public static final void errorWithContent(String message, String content) {
		if(message == null) {
			return; // Do nothing
		}
		
		String text = message + "\n" + content;
		log.error(text);
		
		if(FXUtils.isInitialized()) {
			FXUtils.showExceptionWindow(message, content);
		} else {
			// FX not available, print to stderr
			System.err.println(text);
		}
	}
	
	/** @since 00.02.09 */
	public static final void errorDebug(Throwable throwable) {
		if(AppArguments.isDebugEnabled()) {
			error(throwable);
		}
	}
	
	private static final class InternalResources {
		
		/** @since 00.02.09 */
		private static final Map<String, Version> languageVersions = new HashMap<>();
		/** @since 00.02.09 */
		private static final Map<String, Version> themeVersions = new HashMap<>();
		
		public static final void addLanguage(String name, boolean isExtractable) {
			String path = "language/" + name;
			Language language = resourceStreamAction(path, (s) -> Language.from(path, s));
			ResourceRegistry.languages.registerValue(language.name(), language, isExtractable);
			if(isExtractable) languageVersions.put(language.name(), language.version());
		}
		
		public static final void addTheme(Theme theme, boolean isExtractable) {
			ResourceRegistry.themes.registerValue(theme.name(), theme, isExtractable);
			if(isExtractable) themeVersions.put(theme.name(), theme.version());
		}
		
		public static final void addIcon(String path, boolean isExtractable) {
			Image icon = resourceStreamAction("icon/" + path, Image::new);
			ResourceRegistry.icons.registerValue(path, icon, isExtractable);
		}
		
		@SuppressWarnings("unused")
		public static final void addImage(String path, boolean isExtractable) {
			Image image = resourceStreamAction("image/" + path, Image::new);
			ResourceRegistry.images.registerValue(path, image, isExtractable);
		}
		
		public static final void initializeDefaults() {
			// Languages
			addLanguage("english.ssdf", true);
			addLanguage("czech.ssdf", true);
			// Themes
			addTheme(Theme.ofLight(), true);
			addTheme(Theme.ofDark(), true);
			// Icons
			addIcon("automatic.png", false);
			addIcon("show.png", false);
			addIcon("hide.png", false);
			addIcon("credentials.png", false);
		}
		
		private static final <T> List<String> extract(ResourceNamedRegistry<T> registry, String prefix, String suffix,
				Path pathDest) {
			List<String> extracted = new ArrayList<>();
			if(registry.isEmpty()) return extracted; // Do not create the resource subfolder when no resources are present
			
			for(Entry<String, ResourceRegistryEntry<T>> entry : registry) {
				String name = entry.getKey();
				ResourceRegistryEntry<T> resource = entry.getValue();
				
				// Do not extract the resource, if requested
				if(!resource.isExtractable())
					continue;
				
				T value = resource.value();
				try {
					if(value instanceof Extractable) {
						((Extractable) value).extract(pathDest, MediaDownloader::resourceStream);
					} else {
						String path = prefix + name + suffix;
						Path   file = pathDest.resolve(name + suffix);
						if(!NIO.exists(file)) {
							// Ensure that the parent directory exists
							NIO.createDir(file.getParent());
							// Copy the internal resource's bytes to the destination file
							resourceStreamActionVoid(path, (s) -> NIO.copy(s, file));
						}
					}
					
					extracted.add(name);
				} catch(Exception ex) {
					throw new RuntimeException("Unable to extract internal resource: " + name, ex);
				}
			}
			
			return extracted;
		}
		
		/** @since 00.02.07 */
		private static final <T> void clear(ResourceNamedRegistry<T> registry, List<String> extracted) {
			extracted.stream().forEach(registry::unregister);
		}
		
		public static final void ensure() {
			Path baseDest = Common.resourcesPath();
			// Ensure the folder is existent
			Ignore.callVoid(() -> NIO.createDir(baseDest), MediaDownloader::error);
			// Extract the internal resources to the destination folder
			clear(ResourceRegistry.languages, extract(ResourceRegistry.languages, "language/", ".ssdf", baseDest.resolve("language/")));
			clear(ResourceRegistry.themes,    extract(ResourceRegistry.themes,    "theme/",    "",      baseDest.resolve("theme/")));
			clear(ResourceRegistry.icons,     extract(ResourceRegistry.icons,     "icon/",     "",      baseDest.resolve("icon/")));
			clear(ResourceRegistry.images,    extract(ResourceRegistry.images,    "image/",    "",      baseDest.resolve("image/")));
		}
	}
	
	private static final class ExternalResourcesLoader {
		
		// Must use Callable<?> since generic types do not allow Callable<Map<String, ?>>.
		// The types are checked in the add() method.
		private static final Map<ResourceNamedRegistry<?>, Callable<?>> mapper = new HashMap<>();
		
		public static final <T> void add(ResourceNamedRegistry<T> registry, CheckedFunction<Path, Map<String, T>> function,
				Path path) {
			if((function == null || path == null))
				throw new NullPointerException();
			mapper.put(Objects.requireNonNull(registry), () -> function.apply(path));
		}
		
		private static final <T> void loadToRegistry(ResourceNamedRegistry<T> registry, Map<String, T> data) {
			data.forEach((name, value) -> registry.registerValue(name, value));
		}
		
		@SuppressWarnings("unchecked")
		private static final <T> void load(ResourceNamedRegistry<T> registry, Callable<?> callable) throws Exception {
			loadToRegistry(registry, ((Callable<Map<String, T>>) callable).call());
		}
		
		public static final void load() {
			for(Entry<ResourceNamedRegistry<?>, Callable<?>> entry : mapper.entrySet()) {
				try {
					load(entry.getKey(), entry.getValue());
				} catch(Exception ex) {
					error(ex);
				}
			}
		}
	}
	
	private static final class ExternalResourceChecker {
		
		// This should be done differently, but since the current resource system
		// is written as terribly as it is, we will do it this way.
		private static final List<String> internalLanguages = List.of("english", "czech");
		
		public static final boolean isInternalLanguage(Language language) {
			return language != null && internalLanguages.contains(language.name());
		}
		
		private static final Language getDefaultLanguage() {
			String path = "language/english.ssdf";
			return resourceStreamAction(path, (s) -> Language.from(path, s));
		}
		
		public static final boolean checkLanguage(Language language) {
			if((language == null))
				throw new NullPointerException();
			SSDCollection dataDefault = getDefaultLanguage().translation().getData();
	        SSDCollection dataCurrent = language            .translation().getData();
			return SSDFNamesChecker.check(dataDefault, dataCurrent);
		}
		
		private static final class SSDFNamesChecker {
			
			public static final boolean check(SSDCollection original, SSDCollection other) {
				Deque<Pair<SSDCollection, SSDCollection>> stack = new LinkedList<>();
				stack.push(new Pair<>(original, other));
				while(!stack.isEmpty()) {
					Pair<SSDCollection, SSDCollection> pair = stack.pop();
					for(SSDNode node : pair.a) {
						if(!pair.b.hasDirect(node.getName()))
							return false;
						if(node.isCollection())
							stack.push(new Pair<>((SSDCollection) node, pair.b.getDirectCollection(node.getName())));
					}
				}
				return true;
			}
		}
	}
	
	private static final void loadExternalResources() {
		Path basePath      = Common.resourcesPath();
		Path pathLanguages = basePath.resolve("language/");
		Path pathThemes    = basePath.resolve("theme/"   );
		Path pathIcons     = basePath.resolve("icon/"    );
		Path pathImages    = basePath.resolve("image/"   );
		ExternalResourcesLoader.add(ResourceRegistry.languages, ExternalResources::findLanguages, pathLanguages);
		ExternalResourcesLoader.add(ResourceRegistry.themes,    ExternalResources::findThemes,    pathThemes);
		ExternalResourcesLoader.add(ResourceRegistry.icons,     ExternalResources::findIcons,     pathIcons);
		ExternalResourcesLoader.add(ResourceRegistry.images,    ExternalResources::findImages,    pathImages);
		ExternalResourcesLoader.load();
	}
	
	private static final void checkExternalResources() {
		for(Language language : new ArrayList<>(ResourceRegistry.languages.values())) {
			// Check whether the language is invalid
			if(!ExternalResourceChecker.checkLanguage(language)) {
				// Invalid language, unload it
				ResourceRegistry.languages.unregister(language.name());
				// Check whether we can replace it from the internal languages
				if((ExternalResourceChecker.isInternalLanguage(language))) {
					// Replace the language with the internal one
					InternalResources.addLanguage(language.name() + ".ssdf", true);
				}
			}
		}
	}
	
	private static final void addAutomaticLanguage() {
		// Add automatic language to the language resources
		Language autoLanguage = Languages.autoLanguage();
		ResourceRegistry.languages.registerValue(autoLanguage.name(), autoLanguage);
	}
	
	/** @since 00.02.09 */
	private static final boolean isCheckIntegrityEnabled() {
		// Always check integrity when the application is updated to ensure valid files,
		// but still respect the no-update flag.
		// An unknown previous version means the old update system, where files are not tracked,
		// thus they need to be checked to be sure.
		return AppArguments.isUpdateEnabled()
					&& (previousVersion == Version.UNKNOWN
							|| !VERSION.equals(previousVersion)
							|| configuration.isCheckResourcesIntegrity());
	}
	
	private static final void disposeExternalResources() {
		Path pathBase = Common.resourcesPath();
		try {
			NIO.deleteDir(pathBase.resolve("language"));
			NIO.deleteDir(pathBase.resolve("theme"));
			NIO.deleteDir(pathBase.resolve("icon"));
			NIO.deleteDir(pathBase.resolve("image"));
		} catch(IOException ex) {
			error(ex);
		}
	}
	
	/** @since 00.02.09 */
	private static final void initDefaults() throws ClassNotFoundException {
		// <---- Conversion providers
		Conversions.Providers.register("sune.app.mediadown.ffmpeg.FFmpeg$Provider");
		Conversions.Providers.register("sune.app.mediadown.mkvmerge.MkvMerge$Provider");
		// Conversion providers ---->
		
		// <---- Credentials
		try {
			CredentialsManager credentialsManager = CredentialsManager.instance();
			String proxyCredentialsName = "proxy/default";
			
			if(!credentialsManager.has(proxyCredentialsName)) {
				try(UsernameCredentials defaultCredentials = new UsernameCredentials()) {
					credentialsManager.set(proxyCredentialsName, defaultCredentials);
				}
			}
		} catch(IOException ex) {
			error(ex);
		}
		// Credentials ---->
		
		// <---- Proxy providers
		ProxyManager.register("sune.app.mediadown.builtin.NoneProxyProvider$Factory");
		ProxyManager.register("sune.app.mediadown.builtin.GlobalProxyProvider$Factory");
		ProxyManager.register("sune.app.mediadown.builtin.InternalProxyProvider$Factory");
		// Proxy providers ---->
	}
	
	/** @since 00.02.09 */
	private static final void initGUIDefaults() throws ClassNotFoundException {
		// <---- Credentials GUI
		CredentialsRegistry.registerEntry(CredentialsEntry.of(
			"proxy/default",
			translation().getSingle("credentials.entry.proxy_default.title"),
			() -> ICON
		));
		// Credentials GUI ---->
		
		// <---- Proxy GUI providers
		ProxyProviderGUIRegistry.register("sune.app.mediadown.gui.builtin.GlobalProxyProviderGUI$Factory");
		// Proxy GUI providers ---->
		
		// <---- Configuration window
		// Ensure that main groups are in a specific order
		predefineGroups(
			ApplicationConfiguration.GROUP_GENERAL,
			ApplicationConfiguration.GROUP_UPDATE,
			ApplicationConfiguration.GROUP_DOWNLOAD,
			ApplicationConfiguration.GROUP_CONVERSION,
			ApplicationConfiguration.GROUP_NAMING,
			ApplicationConfiguration.GROUP_PROXY,
			ApplicationConfiguration.GROUP_PLUGINS
		);
		// Built-in form fields
		registerFormField(isOfTypeClass(Password.class, PasswordField::new));
		registerFormField(isOfTypeClass(Language.class, SelectLanguageField::new));
		registerFormField(isOfTypeClass(Theme.class, SelectThemeField::new));
		registerFormField(isOfEnumClass(Channel.class, Channel::values,
			ValueTransformer.of(Channel::valueOf, Enum::name, localValueTranslator(
				ApplicationConfiguration.PROPERTY_UPDATE_CHANNEL, Enum::name
			))
		));
		registerFormField(isOfTypeClass(NamedMediaTitleFormat.class, SelectMediaTitleFormatField::new));
		registerFormField(isOfName(
			ApplicationConfiguration.PROPERTY_NAMING_CUSTOM_MEDIA_TITLE_FORMAT,
			TextFieldMediaTitleFormat::new
		));
		registerFormField(isOfTypeClass(ConversionProvider.class, typeFormFieldSupplier(
			Conversions.Providers.registry()::allValues,
			ValueTransformer.of(
				Conversions.Providers::ofName, ConversionProvider::name,
				localValueTranslator(
					ApplicationConfiguration.PROPERTY_CONVERSION_PROVIDER,
					ConversionProvider::name
				)
			)
		)));
		registerFormField(isOfTypeClass(ProxyProvider.Factory.class, new ProxyProviderFormFieldSupplier()));
		// Configuration window ---->
	}
	
	/** @since 00.02.09 */
	private static final void initTransport() {
		SSDCollection data = configuration.data().getCollection("proxy.providerFactory");
		Transport.ProxyManager.initialize(data);
	}
	
	private static final class GUI {
		
		private static final GUIRegistry<Window<?>> windows = new GUIRegistry<>(true);
		
		/** @since 00.02.09 */
		private static final <T> Initializator<T> initializator(Callable<T> callable) {
			return () -> FXUtils.fxTaskValue(callable);
		}
		
		private static final void registerWindows() {
			windows.register(MainWindow.NAME, initializator(MainWindow::new));
			windows.register(MediaGetterWindow.NAME, initializator(MediaGetterWindow::new));
			windows.register(DownloadConfigurationWindow.NAME, initializator(DownloadConfigurationWindow::new));
			windows.register(ConfigurationWindow.NAME, initializator(ConfigurationWindow::new));
			windows.register(TableWindow.NAME, initializator(TableWindow::new));
			windows.register(MessageWindow.NAME, initializator(MessageWindow::new));
			windows.register(MediaInfoWindow.NAME, initializator(MediaInfoWindow::new));
			windows.register(PreviewWindow.NAME, initializator(PreviewWindow::new));
			windows.register(ClipboardWatcherWindow.NAME, initializator(ClipboardWatcherWindow::new));
			windows.register(AboutWindow.NAME, initializator(AboutWindow::new));
			windows.register(ReportWindow.NAME, initializator(ReportWindow::new));
			windows.register(CredentialsWindow.NAME, initializator(CredentialsWindow::new));
			windows.register(CredentialsEditDialogWindow.NAME, initializator(CredentialsEditDialogWindow::new));
			windows.register(PluginManagerWindow.NAME, initializator(PluginManagerWindow::new));
		}
		
		/** @since 00.02.09 */
		private static interface Initializator<T> {
			
			T initialize() throws Exception;
		}
		
		/** @since 00.02.09 */
		private static final class GUIRegistry<T> {
			
			private final Map<String, RegistryEntry<T>> values = new HashMap<>();
			private final boolean isResetting;
			
			public GUIRegistry(boolean isResetting) {
				this.isResetting = isResetting;
			}
			
			private final RegistryEntry<T> newEntry(Initializator<T> initializator) {
				return isResetting
							? new RegistryEntry.OfResetting<>(initializator)
							: new RegistryEntry.OfCached<>(initializator);
			}
			
			public void register(String name, Initializator<T> initializator) {
				values.computeIfAbsent(name, (k) -> newEntry(initializator));
			}
			
			@SuppressWarnings("unused")
			public void unregister(String name) {
				values.remove(name);
			}
			
			public T get(String name) throws Exception {
				RegistryEntry<T> entry;
				return (entry = values.get(name)) != null ? entry.value() : null;
			}
			
			private static interface RegistryEntry<T> {
				
				static final Object NULL = new Object();
				
				public T value() throws Exception;
				
				static class OfResetting<T> implements RegistryEntry<T> {
					
					private final Initializator<T> initializator;
					
					public OfResetting(Initializator<T> initializator) {
						this.initializator = Objects.requireNonNull(initializator);
					}
					
					@Override
					public T value() throws Exception {
						return initializator.initialize();
					}
				}
				
				static class OfCached<T> implements RegistryEntry<T> {
					
					private final Initializator<T> initializator;
					private Object value = NULL;
					
					public OfCached(Initializator<T> initializator) {
						this.initializator = Objects.requireNonNull(initializator);
					}
					
					@Override
					public T value() throws Exception {
						if(value == NULL) {
							value = initializator.initialize();
						}
						
						@SuppressWarnings("unchecked")
						T casted = (T) value;
						return casted;
					}
				}
			}
		}
	}
	
	private static final void initDefaultPlugins() throws Exception {
		Regex regexPluginPrefix = Regex.of("^plugin\\.(?<name>.*)$");
		Matcher matcher = regexPluginPrefix.matcher();
		
		for(Manifest.ComponentChange change : artifactsCheckState.updatedComponents().changes()) {
			if(!matcher.reset(change.component()).matches()) {
				continue;
			}
			
			String pluginName = matcher.group("name");
			Version oldVersion = Version.of(change.oldVersion());
			Version newVersion = Version.of(change.newVersion());
			UpdateTriggers.OfPlugin.addUpdate(pluginName, oldVersion, newVersion);
			pluginConfigurationsToUpdate.add(pluginName);
		}
	}
	
	private static final void registerPlugins() {
		List<String> onlyPlugins = AppArguments.onlyPlugins();
		
		if(onlyPlugins != null && onlyPlugins.isEmpty()) {
			return; // No plugins should be loaded
		}
		
		Path dir = Common.resourcesPath().resolve("plugin");
		
		// Ignore, if no such folder exists
		if(!NIO.exists(dir)) return;
		
		// Find and register all the plugins
		try {
			Stream<PluginFile> plugins = Files.walk(dir)
				// Filter out only the files
				.filter((p) -> {
					return NIO.isRegularFile(p)
								&& Utils.OfPath.fileType(p).equalsIgnoreCase("jar");
				})
				// Sort files in the same directory lexicographically but put shorter names first
				.sorted((a, b) -> {
					// Check whether the files are in the same directory
					if(a.getParent().equals(b.getParent())) {
						String[] aNames = Utils.OfPath.fileName(a).split("-");
						String[] bNames = Utils.OfPath.fileName(b).split("-");
						int cmp, i = 0, l = Math.min(aNames.length, bNames.length);
						
						do {
							String aName = aNames[i];
							String bName = bNames[i];
							cmp = aName.compareTo(bName);
							++i;
						} while(cmp == 0 && i < l);
						
						// The names are the same up to the smallest length
						if(cmp == 0) {
							// Select the path with smaller length
							return aNames.length < bNames.length ? -1 : 1;
						}
					}
					
					// If they are not in the same directory, use default comparison
					return a.compareTo(b);
				})
				.map((file) -> {
					try {
						// Parse the file and extract all plugin information
						return PluginFile.from(file);
					} catch(Exception ex) {
						error(ex);
					}
					
					// Cannot load, will be filtered out
					return null;
				})
				.filter(Objects::nonNull);
			
			// The value of null (default) allows all plugins (no filter)
			if(onlyPlugins != null && !onlyPlugins.isEmpty()) {
				Set<String> allowed = onlyPlugins.stream()
					.map((s) -> s.toLowerCase(Locale.ROOT))
					.collect(Collectors.toUnmodifiableSet());
				
				plugins = plugins.filter(
					(f) -> allowed.contains(f.getPlugin().instance().name().toLowerCase(Locale.ROOT))
				);
			}
			
			// Add the plugin to the list, so it will be loaded
			plugins.forEachOrdered(Plugins::add);
		} catch(Exception ex) {
			error(ex);
		}
	}
	
	/** @since 00.02.02 */
	public static final class Languages {
		
		private static Language autoLanguage;
		
		private static final String localCode() {
			return Locale.getDefault().getISO3Language();
		}
		
		private static final Language localLanguage(Supplier<Language> defaultLanguage) {
			String code = localCode();
			return ResourceRegistry.languages.values().stream()
					               .filter((l) -> l.code().equalsIgnoreCase(code))
					               .findFirst().orElseGet(defaultLanguage);
		}
		
		public static final Language autoLanguage() {
			if(autoLanguage == null) {
				Language local = localLanguage();
				String currentLanguageName = configuration.data().getDirectString("language");
				boolean isCurrentLanguageAuto = currentLanguageName.equalsIgnoreCase("auto");
				Language currentLanguage = isCurrentLanguageAuto ? local : ResourceRegistry.language(currentLanguageName);
				String title = currentLanguage.translation().getSingle("generic.language.auto");
				autoLanguage = new Language("", "auto", Version.ZERO, title, "auto", local.translation());
			}
			return autoLanguage;
		}
		
		public static final Language localLanguage() {
			return localLanguage(() -> ResourceRegistry.language(defaultLanguageName()));
		}
		
		/** @since 00.02.07 */
		public static final String defaultLanguageName() {
			return "english";
		}
		
		/** @since 00.02.07 */
		public static final String defaultLanguageCode() {
			return "eng";
		}
		
		/** @since 00.02.07 */
		public static final Language currentLanguage() {
			Language language = language();
			return language.code().equalsIgnoreCase("auto") ? localLanguage() : language;
		}
		
		/** @since 00.02.09 */
		private static final Language defaultLanguage() {
			return DefaultLanguage.INSTANCE;
		}
		
		/**
		 * Used only when either the local language or any other language is still not
		 * available. This may happen during an early error when, for example, the program
		 * tries to show the Error window.
		 * @since 00.02.09
		 */
		private static final class DefaultLanguage {
			
			private static final Language INSTANCE = obtainInstance();
			private DefaultLanguage() {}
			
			private static final Language obtainInstance() {
				try(InputStream stream = resourceStream("language/english.ssdf")) {
					return Language.from("", stream);
				} catch(IOException ex) {
					throw new IllegalStateException("Failed to obtain the default language", ex);
				}
			}
		}
	}
	
	/** @since 00.02.09 */
	public static final class Themes {
		
		private Themes() {
		}
		
		public static final Theme defaultTheme() {
			return Theme.ofDefault();
		}
	}
	
	public static final ApplicationConfiguration configuration() {
		return configuration;
	}
	
	public static final Language language() {
		Language language;
		if((language = configuration.language()) == null) {
			return Languages.defaultLanguage();
		}
		
		return language;
	}
	
	public static final Translation translation() {
		return language().translation();
	}
	
	public static final Theme theme() {
		Theme theme;
		if((theme = configuration.theme()) == null) {
			return Themes.defaultTheme();
		}
		
		return theme;
	}
	
	// Will be called automatically when closed properly
	protected static final void dispose() {
		if(!isDisposed.compareAndSet(false, true)) {
			return;
		}
		
		Ignore.callVoid(Plugins::dispose, MediaDownloader::error);
		Ignore.callVoid(Disposables::dispose, MediaDownloader::error);
		Ignore.callVoid(Threads::destroy, MediaDownloader::error);
	}
	
	// https://stackoverflow.com/questions/4159802/how-can-i-restart-a-java-application
	public static final void restart() {
		try {
			Path pathJava = Path.of(System.getProperty("java.home"), "bin", "java");
			Path pathJAR  = Path.of(MediaDownloader.class.getProtectionDomain().getCodeSource().getLocation().toURI());
			if((!pathJAR.getFileName().toString().endsWith(".jar")))
				return;
			List<String> commands = Arrays.asList(pathJava.toAbsolutePath().toString(), "-jar",
			                                      pathJAR .toAbsolutePath().toString());
			new ProcessBuilder(commands).start();
			close();
		} catch(Exception ex) {
			throw new RuntimeException("Unable to restart the application");
		}
	}
	
	public static final void close() {
		dispose();
		
		if(AppArguments.isNoGuiEnabled()) {
			return; // FX was never started
		}
		
		// Ensure that all FX stuff is run in the FX thread
		FXUtils.thread(FXUtils::exit);
	}
	
	public static final Version version() {
		return VERSION;
	}
	
	public static final <W extends Window<?>> W window(String name) {
		@SuppressWarnings("unchecked")
		W casted = Ignore.call(() -> (W) GUI.windows.get(name), MediaDownloader::error);
		return casted;
	}
	
	// Forbid anyone to create an instance of this class
	private MediaDownloader() {
	}
	
	/** @since 00.02.04 */
	private static final class ApplicationConfigurationWrapper extends ApplicationConfiguration {
		
		private final ApplicationConfiguration.Builder builder;
		private final Configuration.Writer writer;
		private ApplicationConfiguration configuration;
		private SSDCollection data;
		
		public ApplicationConfigurationWrapper(Path path) {
			// The properties map is shared and refilled by this wrapper
			super(SSDCollection.empty(), new LinkedHashMap<>());
			builder = ApplicationConfiguration.builder(path);
			writer = new WrapperWriter();
		}
		
		private final ApplicationConfigurationAccessor accessor() {
			return configuration != null ? configuration : builder;
		}
		
		/** Raw builder values before the build, built properties after. */
		private final void refreshProperties() {
			properties.clear();
			
			if(configuration != null) {
				properties.putAll(configuration.properties());
			} else {
				builder.rawData(properties);
			}
		}
		
		public final void loadData(SSDCollection data) {
			builder.loadData(data != null ? this.data = data : this.data);
			refreshProperties();
		}
		
		public final void build() {
			configuration = (ApplicationConfiguration) builder.build();
			refreshProperties();
		}
		
		@Override public Language language() { return accessor().language(); }
		@Override public Theme theme() { return accessor().theme(); }
		@Override public boolean isAutoUpdateCheck() { return accessor().isAutoUpdateCheck(); }
		@Override public int acceleratedDownload() { return accessor().acceleratedDownload(); }
		@Override public int parallelDownloads() { return accessor().parallelDownloads(); }
		@Override public int parallelConversions() { return accessor().parallelConversions(); }
		@Override public boolean computeStreamSize() { return accessor().computeStreamSize(); }
		/** @since 00.02.08 */
		@Override public int requestConnectTimeout() { return accessor().requestConnectTimeout(); }
		/** @since 00.02.08 */
		@Override public int requestReadTimeout() { return accessor().requestReadTimeout(); }
		@Override public boolean isCheckResourcesIntegrity() { return accessor().isCheckResourcesIntegrity(); }
		@Override public boolean isPluginsAutoUpdateCheck() { return accessor().isPluginsAutoUpdateCheck(); }
		/** @since 00.02.05 */
		@Override public Path lastDirectory() { return accessor().lastDirectory(); }
		/** @since 00.02.05 */
		@Override public MediaFormat lastOpenFormat() { return accessor().lastOpenFormat(); }
		/** @since 00.02.05 */
		@Override public MediaFormat lastSaveFormat() { return accessor().lastSaveFormat(); }
		/** @since 00.02.05 */
		@Override public MediaTitleFormat mediaTitleFormat() { return accessor().mediaTitleFormat(); }
		/** @since 00.02.05 */
		@Override public String customMediaTitleFormat() { return accessor().customMediaTitleFormat(); }
		/** @since 00.02.07 */
		@Override public boolean autoEnableClipboardWatcher() { return accessor().autoEnableClipboardWatcher(); }
		/** @since 00.02.09 */
		@Override public ConversionProvider conversionProvider() { return accessor().conversionProvider(); }
		/** @since 00.02.09 */
		@Override public boolean checkMessagesOnStartup() { return accessor().checkMessagesOnStartup(); }
		/** @since 00.02.09 */
		@Override public String reportEmail() { return accessor().reportEmail(); }
		/** @since 00.02.09 */
		@Override public Channel updateChannel() { return accessor().updateChannel(); }
		/** @since 00.02.09 */
		@Override public List<String> updateRegistries() { return accessor().updateRegistries(); }
		/** @since 00.02.09 */
		@Override public Factory proxyProviderFactory() { return accessor().proxyProviderFactory(); }
		/** @since 00.02.09 */
		@Override public boolean proxyAllowFallback() { return accessor().proxyAllowFallback(); }
		/** @since 00.02.09 */
		@Override public int proxyParallelism() { return accessor().proxyParallelism(); }
		@Override public SSDCollection data() { return accessor().data(); }
		/** @since 00.02.07 */
		@Override public boolean reload() { return accessor().reload(); }
		/** @since 00.02.07 */
		@Override public Path path() { return accessor().path(); }
		
		@Override public Configuration.Writer writer() { return writer; }
		
		/** Writes to the builder before the build, to the built configuration after. */
		private final class WrapperWriter extends Configuration.Writer {
			
			private WrapperWriter() {
				super(SSDCollection.empty(), new LinkedHashMap<>());
			}
			
			private final Configuration.Writer delegate() {
				return configuration != null ? configuration.writer() : builder.writer();
			}
			
			@Override
			public Configuration.Writer set(String name, Object value) {
				delegate().set(name, value);
				
				if(configuration == null) {
					refreshProperties();
				}
				
				return this;
			}
			
			@Override
			public Configuration.Writer save(Path destination) throws IOException {
				delegate().save(destination);
				return this;
			}
		}
	}
}
