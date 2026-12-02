package sune.app.mediadown.event.tracker;

public class ConversionTracker extends SimpleTracker {
	
	private double currentTime;
	// Volatile, as it may be set later from another thread
	private volatile double totalTime;
	/** @since 00.02.08 */
	private final boolean isMerge;
	
	public ConversionTracker(double totalTime) {
		this(totalTime, false);
	}
	
	/** @since 00.02.08 */
	public ConversionTracker(double totalTime, boolean isMerge) {
		this.totalTime = totalTime;
		this.isMerge = isMerge;
	}
	
	public void update(double currentTime) {
		this.currentTime = currentTime;
		update();
	}
	
	@Override
	public void visit(TrackerVisitor visitor) {
		visitor.visit(this);
	}
	
	@Override
	public String state() {
		return isMerge ? PipelineStates.MERGE : PipelineStates.CONVERSION;
	}
	
	/** @since 00.02.08 */
	@Override
	public double progress() {
		double totalTime = this.totalTime;
		return totalTime > 0.0 ? currentTime / totalTime : PipelineProgress.INDETERMINATE;
	}
	
	/** @since 00.02.08 */
	public double currentTime() {
		return currentTime;
	}
	
	/** @since 00.02.08 */
	public double totalTime() {
		return totalTime;
	}
	
	/** @since 00.02.09 */
	public boolean hasTotal() {
		return totalTime > 0.0;
	}
	
	/** @since 00.02.09 */
	public void totalTime(double totalTime) {
		this.totalTime = totalTime;
	}
}