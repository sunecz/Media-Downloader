package sune.app.mediadown.configuration;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import sune.app.mediadown.Defaults;
import sune.app.mediadown.MediaDownloader;
import sune.app.mediadown.conversion.ConversionProvider;
import sune.app.mediadown.conversion.Conversions;
import sune.app.mediadown.entity.ProxyProvider;
import sune.app.mediadown.language.Language;
import sune.app.mediadown.media.MediaFormat;
import sune.app.mediadown.media.MediaTitleFormat;
import sune.app.mediadown.media.MediaTitleFormats;
import sune.app.mediadown.media.MediaTitleFormats.NamedMediaTitleFormat;
import sune.app.mediadown.net.Transport;
import sune.app.mediadown.net.Transport.ProxyManager;
import sune.app.mediadown.net.Web;
import sune.app.mediadown.resource.ResourceRegistry;
import sune.app.mediadown.theme.Theme;
import sune.app.mediadown.update.Channel;
import sune.app.mediadown.util.NIO;
import sune.app.mediadown.util.Utils.Ignore;
import sune.util.ssdf2.SSDCollection;
import sune.util.ssdf2.SSDObject;

/** @since 00.02.04 */
public abstract class ApplicationConfiguration extends Configuration implements ApplicationConfigurationAccessor {
	
	private static final String NAME = "application";
	
	/** @since 00.02.09 */
	protected ApplicationConfiguration(SSDCollection data, Map<String, ConfigurationProperty<?>> properties) {
		super(NAME, data, properties);
	}
	
	private static final SSDCollection ofObject(Object... args) {
		if((args.length & 1) != 0) throw new IllegalArgumentException("Odd number of args");
		SSDCollection object = SSDCollection.empty();
		for(int i = 0, l = args.length; i < l; i += 2) object.set(String.valueOf(args[i]), SSDObject.of(args[i + 1]));
		return object;
	}
	
	public static final ApplicationConfiguration.Builder builder(Path path) {
		ApplicationConfiguration.Builder builder = new ApplicationConfiguration.Builder(path);
		
		// ----- General
		builder.addProperty(ConfigurationProperty.ofType(PROPERTY_LANGUAGE, Language.class)
			.inGroup(GROUP_GENERAL)
			.withFactory(() -> Stream.concat(List.of("auto").stream(),
			                                 ResourceRegistry.languages.values().stream()
			                                        .map(Language::name))
	                                 .collect(Collectors.toList()))
			.withTransformer((v) -> v.name(),
			                 (s) -> ResourceRegistry.languages.values().stream()
			                            .filter((l) -> l.name().equals(s))
			                            .findFirst().orElse(null))
			.withDefaultValue("auto"));
		builder.addProperty(ConfigurationProperty.ofType(PROPERTY_THEME, Theme.class)
			.inGroup(GROUP_GENERAL)
			.withFactory(() -> ResourceRegistry.themes.values().stream()
			                        .map(Theme::name)
			                        .collect(Collectors.toList()))
			.withTransformer((v) -> v.name(),
			                 (s) -> ResourceRegistry.themes.values().stream()
			                            .filter((t) -> t.name().equals(s))
			                            .findFirst().orElse(null))
			.withDefaultValue(Theme.ofDefault().name()));
		
		// ----- Update
		builder.addProperty(ConfigurationProperty.ofType(PROPERTY_UPDATE_CHANNEL, Channel.class)
			.inGroup(GROUP_UPDATE)
			.withFactory(() -> Arrays.stream(Channel.values())
				                     .map(Channel::name)
				                     .collect(Collectors.toList()))
			.withTransformer(Enum::name, Channel::valueOf)
			.withDefaultValue(
				!MediaDownloader.VERSION.prerelease().isEmpty()
					? Channel.DEV.name()
					: Channel.STABLE.name()
			));
		builder.addProperty(ConfigurationProperty.ofBoolean(PROPERTY_AUTO_UPDATE_CHECK)
			.inGroup(GROUP_UPDATE)
			.withDefaultValue(true));
		builder.addProperty(ConfigurationProperty.ofBoolean(PROPERTY_CHECK_RESOURCES_INTEGRITY)
			.inGroup(GROUP_UPDATE)
			.withDefaultValue(false));
		builder.addProperty(ConfigurationProperty.ofArray(PROPERTY_UPDATE_REGISTRIES)
			.inGroup(GROUP_UPDATE)
			.withDefaultValues(MediaDownloader.Common.defaultComponentRegistries()));
		
		// ----- Download
		builder.addProperty(ConfigurationProperty.ofInteger(PROPERTY_ACCELERATED_DOWNLOAD)
			.inGroup(GROUP_DOWNLOAD)
			.withDefaultValue(4)
			.withOrder(10));
		builder.addProperty(ConfigurationProperty.ofInteger(PROPERTY_PARALLEL_DOWNLOADS)
			.inGroup(GROUP_DOWNLOAD)
			.withDefaultValue(3)
			.withOrder(20));
		builder.addProperty(ConfigurationProperty.ofBoolean(PROPERTY_COMPUTE_STREAM_SIZE)
			.inGroup(GROUP_DOWNLOAD)
			.withDefaultValue(false)
			.withOrder(30));
		builder.addProperty(ConfigurationProperty.ofInteger(PROPERTY_REQUEST_CONNECT_TIMEOUT)
			.inGroup(GROUP_DOWNLOAD)
			.withDefaultValue(Web.defaultConnectTimeout().toMillis())
			.withOrder(40));
		builder.addProperty(ConfigurationProperty.ofInteger(PROPERTY_REQUEST_READ_TIMEOUT)
			.inGroup(GROUP_DOWNLOAD)
			.withDefaultValue(Web.defaultReadTimeout().toMillis())
			.withOrder(50));
		
		// ----- Conversion
		builder.addProperty(ConfigurationProperty.ofInteger(PROPERTY_PARALLEL_CONVERSIONS)
			.inGroup(GROUP_CONVERSION)
			.withDefaultValue(1));
		builder.addProperty(ConfigurationProperty.ofType(PROPERTY_CONVERSION_PROVIDER, ConversionProvider.class)
			.inGroup(GROUP_CONVERSION)
			.withFactory(Conversions.Providers.registry()::allNames)
			.withTransformer(ConversionProvider::name, Conversions.Providers::ofName)
			.withDefaultValue(Defaults.CONVERSION_PROVIDER_NAME));
		
		// ----- Plugins
		builder.addProperty(ConfigurationProperty.ofBoolean(PROPERTY_PLUGINS_AUTO_UPDATE_CHECK)
			.inGroup(GROUP_PLUGINS)
			.withDefaultValue(true));
		
		// ----- History
		builder.addProperty(ConfigurationProperty.ofType(PROPERTY_HISTORY_LAST_DIRECTORY, Path.class)
			.asHidden(true)
			.withTransformer(Path::toString, NIO::pathOrNull));
		builder.addProperty(ConfigurationProperty.ofType(PROPERTY_HISTORY_LAST_OPEN_FORMAT, MediaFormat.class)
			.asHidden(true)
			.withDefaultValue(MediaFormat.UNKNOWN.name())
			.withTransformer(MediaFormat::name, MediaFormat::fromName));
		builder.addProperty(ConfigurationProperty.ofType(PROPERTY_HISTORY_LAST_SAVE_FORMAT, MediaFormat.class)
			.asHidden(true)
			.withDefaultValue(MediaFormat.UNKNOWN.name())
			.withTransformer(MediaFormat::name, MediaFormat::fromName));
		
		// ----- Naming
		builder.addProperty(ConfigurationProperty.ofType(PROPERTY_NAMING_MEDIA_TITLE_FORMAT, NamedMediaTitleFormat.class)
			.inGroup(GROUP_NAMING)
			.withFactory(() -> Stream.concat(MediaTitleFormats.all().keySet().stream(), Stream.of("custom"))
			                         .collect(Collectors.toList()))
			.withTransformer((v) -> v.name(),
			                 (s) -> Optional.ofNullable(MediaTitleFormats.ofName(s))
			                                .map((v) -> new NamedMediaTitleFormat(s, v))
			                                .orElse(null))
			.withDefaultValue(MediaTitleFormats.defaultName()));
		builder.addProperty(ConfigurationProperty.ofString(PROPERTY_NAMING_CUSTOM_MEDIA_TITLE_FORMAT)
			.inGroup(GROUP_NAMING));
		
		// ----- Other
		builder.addProperty(ConfigurationProperty.ofBoolean(PROPERTY_AUTO_ENABLE_CLIPBOARD_WATCHER)
			.inGroup(GROUP_OTHER)
			.withDefaultValue(false));
		builder.addProperty(ConfigurationProperty.ofBoolean(PROPERTY_CHECK_MESSAGES_ON_STARTUP)
			.inGroup(GROUP_OTHER)
			.withDefaultValue(true));
		builder.addProperty(ConfigurationProperty.ofString(PROPERTY_REPORT_EMAIL)
			.inGroup(GROUP_OTHER));
		
		// ----- Proxy
		builder.addProperty(ConfigurationProperty.ofObjectType(PROPERTY_PROXY_PROVIDER_FACTORY, ProxyProvider.Factory.class)
			.withFactory(
				() -> ProxyManager.factories().stream()
						.map((f) -> ofObject("name", f.name()))
						.collect(Collectors.toList()),
				(l, v) -> {
					String n = v.getDirectString("name");
					return l.stream().anyMatch((i) -> n.equals(i.getDirectString("name", null)));
				}
			)
			.withTransformer(
				(f) -> ofObject("name", f.name()),
				(n) -> ProxyManager.factory(n.getDirectString("name"))
			)
			.inGroup(GROUP_PROXY)
			.withDefaultValue(ofObject("name", "none")));
		builder.addProperty(ConfigurationProperty.ofBoolean(PROPERTY_PROXY_ALLOW_FALLBACK)
			.inGroup(GROUP_PROXY)
			.withDefaultValue(true));
		builder.addProperty(ConfigurationProperty.ofInteger(PROPERTY_PROXY_PARALLELISM)
			.inGroup(GROUP_PROXY)
			.withDefaultValue(Transport.PARALLELISM_UNBOUNDED));
		
		return builder;
	}
	
	/** @since 00.02.09 */
	private static final class Built extends ApplicationConfiguration {
		
		private final Path path;
		
		private Language language;
		private Theme theme;
		private boolean autoUpdateCheck;
		private int acceleratedDownload;
		private int parallelDownloads;
		private int parallelConversions;
		private boolean computeStreamSize;
		/** @since 00.02.08 */
		private int requestConnectTimeout;
		/** @since 00.02.08 */
		private int requestReadTimeout;
		private boolean checkResourcesIntegrity;
		private boolean plugins_autoUpdateCheck;
		/** @since 00.02.05 */
		private Path history_lastDirectory;
		/** @since 00.02.05 */
		private MediaFormat history_lastOpenFormat;
		/** @since 00.02.05 */
		private MediaFormat history_lastSaveFormat;
		/** @since 00.02.05 */
		private MediaTitleFormat naming_mediaTitleFormat;
		/** @since 00.02.05 */
		private String naming_customMediaTitleFormat;
		/** @since 00.02.07 */
		private boolean autoEnableClipboardWatcher;
		/** @since 00.02.09 */
		private ConversionProvider conversionProvider;
		/** @since 00.02.09 */
		private boolean checkMessagesOnStartup;
		/** @since 00.02.09 */
		private String reportEmail;
		/** @since 00.02.09 */
		private Channel update_channel;
		/** @since 00.02.09 */
		private List<String> update_registries;
		/** @since 00.02.09 */
		private ProxyProvider.Factory proxy_providerFactory;
		/** @since 00.02.09 */
		private boolean proxy_allowFallback;
		/** @since 00.02.09 */
		private int proxy_parallelism;
		
		private Built(Path path, SSDCollection data, Map<String, ConfigurationProperty<?>> properties) {
			super(data, properties);
			this.path = Objects.requireNonNull(path);
			this.loadFields();
		}
		
		private final void loadFields() {
			autoUpdateCheck = booleanValue(PROPERTY_AUTO_UPDATE_CHECK);
			acceleratedDownload = intValue(PROPERTY_ACCELERATED_DOWNLOAD);
			parallelDownloads = intValue(PROPERTY_PARALLEL_DOWNLOADS);
			parallelConversions = intValue(PROPERTY_PARALLEL_CONVERSIONS);
			computeStreamSize = booleanValue(PROPERTY_COMPUTE_STREAM_SIZE);
			requestConnectTimeout = intValue(PROPERTY_REQUEST_CONNECT_TIMEOUT);
			requestReadTimeout = intValue(PROPERTY_REQUEST_READ_TIMEOUT);
			checkResourcesIntegrity = booleanValue(PROPERTY_CHECK_RESOURCES_INTEGRITY);
			plugins_autoUpdateCheck = booleanValue(PROPERTY_PLUGINS_AUTO_UPDATE_CHECK);
			language = Optional.ofNullable(ResourceRegistry.language(stringValue(PROPERTY_LANGUAGE)))
					           .orElseGet(() -> ResourceRegistry.language("english"));
			theme = Optional.ofNullable(ResourceRegistry.theme(stringValue(PROPERTY_THEME)))
					        .orElseGet(Theme::ofDefault);
			history_lastDirectory = Optional.<Path>ofNullable(typeValue(PROPERTY_HISTORY_LAST_DIRECTORY))
					                        .filter(Files::isDirectory)
					                        .orElse(null);
			history_lastOpenFormat = Optional.<MediaFormat>ofNullable(typeValue(PROPERTY_HISTORY_LAST_OPEN_FORMAT))
					                         .orElse(MediaFormat.UNKNOWN);
			history_lastSaveFormat = Optional.<MediaFormat>ofNullable(typeValue(PROPERTY_HISTORY_LAST_SAVE_FORMAT))
					                         .orElse(MediaFormat.UNKNOWN);
			
			// Initialize the custom media title format first, so we can register it before getting
			// the actual media title format that will be used throughout the program.
			naming_customMediaTitleFormat = Optional.ofNullable(stringValue(PROPERTY_NAMING_CUSTOM_MEDIA_TITLE_FORMAT))
					                                .map((s) -> Ignore.call(() -> MediaTitleFormat.of(s)) != null ? s : null)
					                                .orElse(null);
			
			// Register the custom media title format, if present
			if(naming_customMediaTitleFormat != null && !naming_customMediaTitleFormat.isEmpty()) {
				Ignore.callVoid(() -> MediaTitleFormats.register("custom", MediaTitleFormat.of(naming_customMediaTitleFormat)));
			}
			
			naming_mediaTitleFormat = Optional.<NamedMediaTitleFormat>ofNullable(typeValue(PROPERTY_NAMING_MEDIA_TITLE_FORMAT))
					                          .map(NamedMediaTitleFormat::format)
					                          .orElseGet(MediaTitleFormats::ofDefault);
			
			autoEnableClipboardWatcher = booleanValue(PROPERTY_AUTO_ENABLE_CLIPBOARD_WATCHER);
			conversionProvider = Conversions.Providers.ofName(stringValue(PROPERTY_CONVERSION_PROVIDER));
			checkMessagesOnStartup = booleanValue(PROPERTY_CHECK_MESSAGES_ON_STARTUP);
			reportEmail = stringValue(PROPERTY_REPORT_EMAIL);
			update_channel = Channel.valueOf(stringValue(PROPERTY_UPDATE_CHANNEL));
			update_registries = arrayValue(PROPERTY_UPDATE_REGISTRIES).values().stream()
				.map(String::valueOf)
				.collect(Collectors.toList());
			proxy_providerFactory = ProxyManager.factory(
				objectTypeValue(PROPERTY_PROXY_PROVIDER_FACTORY)
					.getDirectString("name", null)
			);
			proxy_allowFallback = booleanValue(PROPERTY_PROXY_ALLOW_FALLBACK);
			proxy_parallelism = intValue(PROPERTY_PROXY_PARALLELISM);
		}
		
		/** @since 00.02.07 */
		@Override
		public boolean reload() {
			loadFields();
			return true;
		}
		
		/** @since 00.02.05 */
		@Override public Path path() { return path; }
		@Override public Language language() { return language; }
		@Override public Theme theme() { return theme; }
		@Override public boolean isAutoUpdateCheck() { return autoUpdateCheck; }
		@Override public int acceleratedDownload() { return acceleratedDownload; }
		@Override public int parallelDownloads() { return parallelDownloads; }
		@Override public int parallelConversions() { return parallelConversions; }
		@Override public boolean computeStreamSize() { return computeStreamSize; }
		/** @since 00.02.08 */
		@Override public int requestConnectTimeout() { return requestConnectTimeout; }
		/** @since 00.02.08 */
		@Override public int requestReadTimeout() { return requestReadTimeout; }
		@Override public boolean isCheckResourcesIntegrity() { return checkResourcesIntegrity; }
		@Override public boolean isPluginsAutoUpdateCheck() { return plugins_autoUpdateCheck; }
		/** @since 00.02.05 */
		@Override public Path lastDirectory() { return history_lastDirectory; }
		/** @since 00.02.05 */
		@Override public MediaFormat lastOpenFormat() { return history_lastOpenFormat; }
		/** @since 00.02.05 */
		@Override public MediaFormat lastSaveFormat() { return history_lastSaveFormat; }
		/** @since 00.02.05 */
		@Override public MediaTitleFormat mediaTitleFormat() { return naming_mediaTitleFormat; }
		/** @since 00.02.05 */
		@Override public String customMediaTitleFormat() { return naming_customMediaTitleFormat; }
		/** @since 00.02.07 */
		@Override public boolean autoEnableClipboardWatcher() { return autoEnableClipboardWatcher; }
		/** @since 00.02.09 */
		@Override public ConversionProvider conversionProvider() { return conversionProvider; }
		/** @since 00.02.09 */
		@Override public boolean checkMessagesOnStartup() { return checkMessagesOnStartup; }
		/** @since 00.02.09 */
		@Override public String reportEmail() { return reportEmail; }
		/** @since 00.02.09 */
		@Override public Channel updateChannel() { return update_channel; }
		/** @since 00.02.09 */
		@Override public List<String> updateRegistries() { return update_registries; }
		/** @since 00.02.09 */
		@Override public ProxyProvider.Factory proxyProviderFactory() { return proxy_providerFactory; }
		/** @since 00.02.09 */
		@Override public boolean proxyAllowFallback() { return proxy_allowFallback; }
		/** @since 00.02.09 */
		@Override public int proxyParallelism() { return proxy_parallelism; }
	}
	
	public static final class Builder extends Configuration.Builder implements ApplicationConfigurationAccessor {
		
		private final Path path;
		
		public Builder(Path path) {
			super(NAME);
			this.path = Objects.requireNonNull(path);
		}
		
		@Override
		public Configuration build() {
			Map<String, ConfigurationProperty<?>> builtProperties = new LinkedHashMap<>();
			SSDCollection data = data(builtProperties);
			return new Built(path, data, builtProperties);
		}
		
		@Override
		public Language language() {
			return Optional.ofNullable(ResourceRegistry.language(accessor().stringValue(PROPERTY_LANGUAGE)))
					       .orElseGet(() -> ResourceRegistry.language("english"));
		}
		
		@Override
		public Theme theme() {
			return Optional.ofNullable(ResourceRegistry.theme(accessor().stringValue(PROPERTY_THEME)))
					       .orElseGet(Theme::ofDefault);
		}
		
		@Override
		public boolean isAutoUpdateCheck() {
			return accessor().booleanValue(PROPERTY_AUTO_UPDATE_CHECK);
		}
		
		@Override
		public int acceleratedDownload() {
			return accessor().intValue(PROPERTY_ACCELERATED_DOWNLOAD);
		}
		
		@Override
		public int parallelDownloads() {
			return accessor().intValue(PROPERTY_PARALLEL_DOWNLOADS);
		}
		
		@Override
		public int parallelConversions() {
			return accessor().intValue(PROPERTY_PARALLEL_CONVERSIONS);
		}
		
		@Override
		public boolean computeStreamSize() {
			return accessor().booleanValue(PROPERTY_COMPUTE_STREAM_SIZE);
		}
		
		/** @since 00.02.08 */
		@Override
		public int requestConnectTimeout() {
			return accessor().intValue(PROPERTY_REQUEST_CONNECT_TIMEOUT);
		}
		
		/** @since 00.02.08 */
		@Override
		public int requestReadTimeout() {
			return accessor().intValue(PROPERTY_REQUEST_READ_TIMEOUT);
		}
		
		@Override
		public boolean isCheckResourcesIntegrity() {
			return accessor().booleanValue(PROPERTY_CHECK_RESOURCES_INTEGRITY);
		}
		
		@Override
		public boolean isPluginsAutoUpdateCheck() {
			return accessor().booleanValue(PROPERTY_PLUGINS_AUTO_UPDATE_CHECK);
		}
		
		/** @since 00.02.05 */
		@Override
		public Path lastDirectory() {
			return Optional.ofNullable(accessor().stringValue(PROPERTY_HISTORY_LAST_DIRECTORY))
						   .map(Path::of).filter(Files::isDirectory).orElse(null);
		}
		
		/** @since 00.02.05 */
		@Override
		public MediaFormat lastOpenFormat() {
			return Optional.ofNullable(accessor().stringValue(PROPERTY_HISTORY_LAST_OPEN_FORMAT))
						   .map(MediaFormat::fromName).orElse(MediaFormat.UNKNOWN);
		}
		
		/** @since 00.02.05 */
		@Override
		public MediaFormat lastSaveFormat() {
			return Optional.ofNullable(accessor().stringValue(PROPERTY_HISTORY_LAST_SAVE_FORMAT))
						   .map(MediaFormat::fromName).orElse(MediaFormat.UNKNOWN);
		}
		
		/** @since 00.02.05 */
		@Override
		public MediaTitleFormat mediaTitleFormat() {
			return Optional.ofNullable(accessor().stringValue(PROPERTY_NAMING_MEDIA_TITLE_FORMAT))
					       .map(MediaTitleFormats::ofName).orElseGet(MediaTitleFormats::ofDefault);
		}
		
		/** @since 00.02.05 */
		@Override
		public String customMediaTitleFormat() {
			return accessor().stringValue(PROPERTY_NAMING_CUSTOM_MEDIA_TITLE_FORMAT);
		}
		
		/** @since 00.02.07 */
		@Override
		public boolean autoEnableClipboardWatcher() {
			return accessor().booleanValue(PROPERTY_AUTO_ENABLE_CLIPBOARD_WATCHER);
		}
		
		/** @since 00.02.09 */
		@Override
		public ConversionProvider conversionProvider() {
			return Conversions.Providers.ofName(accessor().stringValue(PROPERTY_CONVERSION_PROVIDER));
		}
		
		/** @since 00.02.09 */
		@Override
		public boolean checkMessagesOnStartup() {
			return accessor().booleanValue(PROPERTY_CHECK_MESSAGES_ON_STARTUP);
		}
		
		/** @since 00.02.09 */
		@Override
		public String reportEmail() {
			return accessor().stringValue(PROPERTY_REPORT_EMAIL);
		}
		
		/** @since 00.02.09 */
		@Override
		public Channel updateChannel() {
			return Channel.valueOf(accessor().stringValue(PROPERTY_UPDATE_CHANNEL));
		}
		
		/** @since 00.02.09 */
		@Override
		public List<String> updateRegistries() {
			return accessor().arrayValue(PROPERTY_UPDATE_REGISTRIES).values().stream()
						.map(String::valueOf)
						.collect(Collectors.toList());
		}
		
		/** @since 00.02.09 */
		@Override
		public ProxyProvider.Factory proxyProviderFactory() {
			return ProxyManager.factory(
				accessor()
					.objectTypeValue(PROPERTY_PROXY_PROVIDER_FACTORY)
					.getDirectString("name", null)
			);
		}
		
		/** @since 00.02.09 */
		@Override
		public boolean proxyAllowFallback() {
			return accessor().booleanValue(PROPERTY_PROXY_ALLOW_FALLBACK);
		}
		
		/** @since 00.02.09 */
		@Override
		public int proxyParallelism() {
			return accessor().intValue(PROPERTY_PROXY_PARALLELISM);
		}
		
		@Override
		public SSDCollection data() {
			return accessor().data();
		}
		
		/** @since 00.02.07 */
		@Override
		public boolean reload() {
			// Do nothing
			return true;
		}
		
		/** @since 00.02.07 */
		@Override
		public Path path() {
			return path;
		}
	}
}