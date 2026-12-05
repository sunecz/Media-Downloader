package sune.app.mediadown.ffmpeg;

import java.nio.file.Path;
import java.util.function.Consumer;

import sune.api.process.ReadOnlyProcess;
import sune.app.mediadown.conversion.ConversionCommand;
import sune.app.mediadown.conversion.SimpleConverter;
import sune.app.mediadown.event.ConversionEvent;
import sune.app.mediadown.event.tracker.ConversionTracker;
import sune.app.mediadown.event.tracker.TrackerManager;
import sune.app.mediadown.ffmpeg.FFmpeg.Options;
import sune.app.mediadown.media.MediaConstants;
import sune.app.mediadown.util.Regex;
import sune.app.mediadown.util.Regex.ReusableMatcher;
import sune.app.mediadown.util.Utils;

/** @since 00.02.08 */
public final class FFmpegConverter extends SimpleConverter {
	
	private static final Regex REGEX_LINE_PROGRESS = Regex.of("^(?:frame|size)=.*?time=(-?\\d+:\\d+:\\d+(?:\\.\\d+)?)\\s.*$");
	
	private final ReusableMatcher matcher = REGEX_LINE_PROGRESS.reusableMatcher();
	/** @since 00.02.09 */
	private final DurationScanner durationScanner = new DurationScanner();
	private ConversionTracker.OfTime tracker;
	
	public FFmpegConverter(TrackerManager trackerManager) {
		super(trackerManager);
	}
	
	@Override
	protected ConversionCommand checkCommand(ConversionCommand command) {
		if(!(command instanceof FFmpeg.Command)) {
			throw new IllegalArgumentException("Not an FFmpeg command");
		}
		
		return command;
	}
	
	@Override
	protected ConversionCommand.Builder builder(ConversionCommand command) {
		return FFmpeg.Command.builder((FFmpeg.Command) command);
	}
	
	@Override
	protected ReadOnlyProcess createProcess(Consumer<String> listener) {
		return FFmpeg.createAsynchronousProcess(listener);
	}
	
	@Override
	protected ConversionTracker createTracker(ConversionCommand altered) {
		double duration = command.metadata().get("duration", MediaConstants.UNKNOWN_DURATION);
		boolean isMerge = altered.outputs().stream().allMatch((o) -> o.options().contains(Options.codecCopy()));
		return tracker = new ConversionTracker.OfTime(duration, isMerge);
	}
	
	@Override
	protected void handleOutput(String line) {
		matcher.reset(line);
		
		if(!matcher.matches()) {
			// Not progress, maybe a duration
			if(!tracker.hasTotal()) {
				durationScanner.accept(line);
			}
			
			return;
		}
		
		if(!tracker.hasTotal() && durationScanner.isKnown()) {
			tracker.totalTime(durationScanner.duration());
		}
		
		tracker.update(Utils.convertToSeconds(matcher.group(1)));
		eventRegistry.call(ConversionEvent.UPDATE, this);
	}
	
	@Override
	protected String logPrefix() {
		return "ffmpeg-converter-";
	}
	
	@Override
	protected String failureMessage(int exitCode, Path log) {
		return String.format(
			"FFmpeg exited with non-zero code: %d.%s", exitCode,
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
	public FFmpeg.Command command() {
		return (FFmpeg.Command) command;
	}
}
