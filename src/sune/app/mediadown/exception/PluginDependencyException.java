package sune.app.mediadown.exception;

/** @since 00.02.09 */
public class PluginDependencyException extends IllegalStateException {
	
	private static final long serialVersionUID = 4318206573920184563L;
	
	public PluginDependencyException(String message) {
		super(message);
	}
}
