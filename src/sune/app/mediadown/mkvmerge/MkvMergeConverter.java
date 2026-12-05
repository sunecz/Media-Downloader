package sune.app.mediadown.mkvmerge;

import java.nio.file.Path;
import java.util.function.Consumer;

import sune.api.process.ReadOnlyProcess;
import sune.app.mediadown.conversion.ConversionCommand;
import sune.app.mediadown.conversion.SimpleConverter;
import sune.app.mediadown.event.ConversionEvent;
import sune.app.mediadown.event.tracker.ConversionTracker;
import sune.app.mediadown.event.tracker.TrackerManager;
import sune.app.mediadown.util.Regex;
import sune.app.mediadown.util.Regex.ReusableMatcher;

/** @since 00.02.09 */
public final class MkvMergeConverter extends SimpleConverter {
	
	private static final Regex REGEX_LINE_PROGRESS = Regex.of("^#GUI#progress (\\d+)%\\s*$");
	private static final String PREFIX_LINE_ERROR = "#GUI#error ";
	
	private final ReusableMatcher matcher = REGEX_LINE_PROGRESS.reusableMatcher();
	private ConversionTracker.OfPercentage tracker;
	private volatile String errorMessage;
	
	public MkvMergeConverter(TrackerManager trackerManager) {
		super(trackerManager);
	}
	
	@Override
	protected ConversionCommand checkCommand(ConversionCommand command) {
		if(!(command instanceof MkvMerge.Command)) {
			throw new IllegalArgumentException("Not an mkvmerge command");
		}
		
		return command;
	}
	
	@Override
	protected ConversionCommand.Builder builder(ConversionCommand command) {
		return MkvMerge.Command.builder((MkvMerge.Command) command);
	}
	
	@Override
	protected ReadOnlyProcess createProcess(Consumer<String> listener) {
		return MkvMerge.createAsynchronousProcess(listener);
	}
	
	@Override
	protected ConversionTracker createTracker(ConversionCommand altered) {
		return tracker = new ConversionTracker.OfPercentage(true);
	}
	
	@Override
	protected void handleOutput(String line) {
		matcher.reset(line);
		
		if(!matcher.matches()) {
			// Not progress, maybe an error
			if(errorMessage == null && line.startsWith(PREFIX_LINE_ERROR)) {
				errorMessage = line.substring(PREFIX_LINE_ERROR.length()).strip();
			}
			
			return;
		}
		
		tracker.update(Integer.parseInt(matcher.group(1)) / 100.0);
		eventRegistry.call(ConversionEvent.UPDATE, this);
	}
	
	@Override
	protected String logPrefix() {
		return "mkvmerge-converter-";
	}
	
	@Override
	protected boolean isSuccess(int exitCode) {
		// Exit code 1 only means that there were warnings
		return exitCode == 0 || exitCode == 1;
	}
	
	@Override
	protected String failureMessage(int exitCode, Path log) {
		return String.format(
			"mkvmerge exited with non-zero code: %d.%s%s If the input format is not supported, "
				+ "switch the conversion provider to ffmpeg.",
			exitCode,
			errorMessage != null ? " " + errorMessage : "",
			log != null
				? String.format(" See %s for details.", log.toAbsolutePath().toString())
				: ""
		);
	}
	
	@Override
	protected void dispose() {
		matcher.dispose();
	}
	
	@Override
	public MkvMerge.Command command() {
		return (MkvMerge.Command) command;
	}
}
