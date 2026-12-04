package sune.app.mediadown.event.tracker;

import java.util.concurrent.TimeUnit;

import sune.app.mediadown.util.Utils;

public abstract class ConversionTracker extends SimpleTracker {
	
	/** @since 00.02.08 */
	private final boolean isMerge;
	
	/** @since 00.02.09 */
	protected ConversionTracker(boolean isMerge) {
		this.isMerge = isMerge;
	}
	
	/** @since 00.02.09 */
	public abstract String current();
	/** @since 00.02.09 */
	public abstract String total();
	
	@Override
	public void visit(TrackerVisitor visitor) {
		visitor.visit(this);
	}
	
	@Override
	public String state() {
		return isMerge ? PipelineStates.MERGE : PipelineStates.CONVERSION;
	}
	
	/** @since 00.02.09 */
	public static final class OfTime extends ConversionTracker {
		
		private double currentTime;
		// Volatile, as it may be set later from another thread
		private volatile double totalTime;
		
		public OfTime(double totalTime) {
			this(totalTime, false);
		}
		
		public OfTime(double totalTime, boolean isMerge) {
			super(isMerge);
			this.totalTime = totalTime;
		}
		
		public void update(double currentTime) {
			this.currentTime = currentTime;
			update();
		}
		
		@Override
		public double progress() {
			double totalTime = this.totalTime;
			return totalTime > 0.0 ? currentTime / totalTime : PipelineProgress.INDETERMINATE;
		}
		
		@Override
		public String current() {
			return Utils.OfFormat.time(currentTime, TimeUnit.SECONDS, false);
		}
		
		@Override
		public String total() {
			return Utils.OfFormat.time(totalTime, TimeUnit.SECONDS, false);
		}
		
		public double currentTime() {
			return currentTime;
		}
		
		public double totalTime() {
			return totalTime;
		}
		
		public void totalTime(double totalTime) {
			this.totalTime = totalTime;
		}
		
		public boolean hasTotal() {
			return totalTime > 0.0;
		}
	}
	
	/** @since 00.02.09 */
	public static final class OfPercentage extends ConversionTracker {
		
		private volatile double percentage;
		
		public OfPercentage(boolean isMerge) {
			super(isMerge);
		}
		
		public void update(double percentage) {
			this.percentage = percentage;
			update();
		}
		
		@Override
		public double progress() {
			return percentage;
		}
		
		@Override
		public String current() {
			return null;
		}
		
		@Override
		public String total() {
			return null;
		}
	}
}
