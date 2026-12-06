package sune.app.mediadown.configuration;

import java.nio.file.Path;
import java.util.List;

import sune.app.mediadown.conversion.ConversionProvider;
import sune.app.mediadown.entity.ProxyProvider;
import sune.app.mediadown.language.Language;
import sune.app.mediadown.media.MediaFormat;
import sune.app.mediadown.media.MediaTitleFormat;
import sune.app.mediadown.theme.Theme;
import sune.app.mediadown.update.Channel;
import sune.util.ssdf2.SSDCollection;

/** @since 00.02.04 */
public interface ApplicationConfigurationAccessor extends ConfigurationLocatable, ConfigurationReloadable {
	
	// ----- Names of configuration groups
	/** @since 00.02.07 */
	public static final String GROUP_GENERAL = "general";
	/** @since 00.02.09 */
	public static final String GROUP_UPDATE = "update";
	/** @since 00.02.07 */
	public static final String GROUP_DOWNLOAD = "download";
	/** @since 00.02.07 */
	public static final String GROUP_CONVERSION = "conversion";
	/** @since 00.02.07 */
	public static final String GROUP_PLUGINS = "plugins";
	/** @since 00.02.07 */
	public static final String GROUP_NAMING = "naming";
	/** @since 00.02.07 */
	public static final String GROUP_OTHER = "other";
	/** @since 00.02.09 */
	public static final String GROUP_PROXY = "proxy";
	
	// ----- Names of configuration properties
	public static final String PROPERTY_LANGUAGE = "language";
	public static final String PROPERTY_THEME = "theme";
	public static final String PROPERTY_AUTO_UPDATE_CHECK = "autoUpdateCheck";
	public static final String PROPERTY_ACCELERATED_DOWNLOAD = "acceleratedDownload";
	public static final String PROPERTY_PARALLEL_DOWNLOADS = "parallelDownloads";
	public static final String PROPERTY_PARALLEL_CONVERSIONS = "parallelConversions";
	public static final String PROPERTY_COMPUTE_STREAM_SIZE = "computeStreamSize";
	/** @since 00.02.08 */
	public static final String PROPERTY_REQUEST_CONNECT_TIMEOUT = "requestConnectTimeout";
	/** @since 00.02.08 */
	public static final String PROPERTY_REQUEST_READ_TIMEOUT = "requestReadTimeout";
	public static final String PROPERTY_CHECK_RESOURCES_INTEGRITY = "checkResourcesIntegrity";
	public static final String PROPERTY_PLUGINS_AUTO_UPDATE_CHECK = "plugins.autoUpdateCheck";
	/** @since 00.02.05 */
	public static final String PROPERTY_HISTORY_LAST_DIRECTORY = "history.lastDirectory";
	/** @since 00.02.05 */
	public static final String PROPERTY_HISTORY_LAST_OPEN_FORMAT = "history.lastOpenFormat";
	/** @since 00.02.05 */
	public static final String PROPERTY_HISTORY_LAST_SAVE_FORMAT = "history.lastSaveFormat";
	/** @since 00.02.05 */
	public static final String PROPERTY_NAMING_MEDIA_TITLE_FORMAT = "naming.mediaTitleFormat";
	/** @since 00.02.05 */
	public static final String PROPERTY_NAMING_CUSTOM_MEDIA_TITLE_FORMAT = "naming.customMediaTitleFormat";
	/** @since 00.02.07 */
	public static final String PROPERTY_AUTO_ENABLE_CLIPBOARD_WATCHER = "autoEnableClipboardWatcher";
	/** @since 00.02.09 */
	public static final String PROPERTY_CONVERSION_PROVIDER = "conversionProvider";
	/** @since 00.02.09 */
	public static final String PROPERTY_CHECK_MESSAGES_ON_STARTUP = "checkMessagesOnStartup";
	/** @since 00.02.09 */
	public static final String PROPERTY_REPORT_EMAIL = "report.email";
	/** @since 00.02.09 */
	public static final String PROPERTY_UPDATE_CHANNEL = "update.channel";
	/** @since 00.02.09 */
	public static final String PROPERTY_UPDATE_REGISTRIES = "update.registries";
	/** @since 00.02.09 */
	public static final String PROPERTY_PROXY_PROVIDER_FACTORY = "proxy.providerFactory";
	/** @since 00.02.09 */
	public static final String PROPERTY_PROXY_ALLOW_FALLBACK = "proxy.allowFallback";
	/** @since 00.02.09 */
	public static final String PROPERTY_PROXY_PARALLELISM = "proxy.parallelism";
	
	Language language();
	Theme theme();
	boolean isAutoUpdateCheck();
	int acceleratedDownload();
	int parallelDownloads();
	int parallelConversions();
	boolean computeStreamSize();
	/** @since 00.02.08 */
	int requestConnectTimeout();
	/** @since 00.02.08 */
	int requestReadTimeout();
	boolean isCheckResourcesIntegrity();
	boolean isPluginsAutoUpdateCheck();
	/** @since 00.02.05 */
	Path lastDirectory();
	/** @since 00.02.05 */
	MediaFormat lastOpenFormat();
	/** @since 00.02.05 */
	MediaFormat lastSaveFormat();
	/** @since 00.02.05 */
	MediaTitleFormat mediaTitleFormat();
	/** @since 00.02.05 */
	String customMediaTitleFormat();
	/** @since 00.02.07 */
	boolean autoEnableClipboardWatcher();
	/** @since 00.02.09 */
	ConversionProvider conversionProvider();
	/** @since 00.02.09 */
	boolean checkMessagesOnStartup();
	/** @since 00.02.09 */
	String reportEmail();
	/** @since 00.02.09 */
	Channel updateChannel();
	/** @since 00.02.09 */
	List<String> updateRegistries();
	/** @since 00.02.09 */
	ProxyProvider.Factory proxyProviderFactory();
	/** @since 00.02.09 */
	boolean proxyAllowFallback();
	/** @since 00.02.09 */
	int proxyParallelism();
	
	SSDCollection data();
}