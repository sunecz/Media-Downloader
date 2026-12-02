package sune.app.mediadown.ffmpeg;

import sune.app.mediadown.media.MediaConstants;
import sune.app.mediadown.util.Regex;
import sune.app.mediadown.util.Regex.ReusableMatcher;
import sune.app.mediadown.util.Utils;

/**
 * Gets the input duration from the {@code Duration:} lines of the FFmpeg output (log level info).
 * @since 00.02.09
 */
final class DurationScanner {
	
	private static final Regex REGEX_LINE_DURATION = Regex.of("^\\s*Duration:\\s*(\\d+:\\d+:\\d+(?:\\.\\d+)?),.*$");
	
	private final ReusableMatcher matcher = REGEX_LINE_DURATION.reusableMatcher();
	private double duration = MediaConstants.UNKNOWN_DURATION;
	
	/** Keeps the shortest positive duration. Returns whether the line is a duration line. */
	public boolean accept(String line) {
		matcher.reset(line);
		
		if(!matcher.matches()) {
			return false;
		}
		
		double value = Utils.convertToSeconds(matcher.group(1));
		
		if(value > 0.0 && (!isKnown() || value < duration)) {
			duration = value;
		}
		
		return true;
	}
	
	public boolean isKnown() {
		return duration > 0.0;
	}
	
	public double duration() {
		return duration;
	}
	
	public void reset() {
		duration = MediaConstants.UNKNOWN_DURATION;
	}
}
