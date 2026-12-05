package sune.app.mediadown.conversion;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import sune.api.process.ReadOnlyProcess;
import sune.app.mediadown.InternalState;
import sune.app.mediadown.TaskStates;
import sune.app.mediadown.conversion.ConversionCommand.Input;
import sune.app.mediadown.conversion.ConversionCommand.Output;
import sune.app.mediadown.entity.Converter;
import sune.app.mediadown.event.ConversionEvent;
import sune.app.mediadown.event.Event;
import sune.app.mediadown.event.EventRegistry;
import sune.app.mediadown.event.Listener;
import sune.app.mediadown.event.tracker.ConversionTracker;
import sune.app.mediadown.event.tracker.TrackerManager;
import sune.app.mediadown.util.NIO;
import sune.app.mediadown.util.Pair;
import sune.app.mediadown.util.ProcessUtils;
import sune.app.mediadown.util.Utils;
import sune.app.mediadown.util.Utils.Ignore;

/**
 * Base of converters that run an external program once, write into a temporary output
 * and then move it to the final path.
 * @since 00.02.09
 */
public abstract class SimpleConverter implements Converter {
	
	protected final InternalState state = new InternalState(TaskStates.INITIAL);
	protected final EventRegistry<ConversionEvent> eventRegistry = new EventRegistry<>();
	protected final TrackerManager trackerManager;
	
	protected ReadOnlyProcess process;
	protected ConversionCommand command;
	protected ConversionCommand altered;
	protected Path logPath;
	protected BufferedWriter writerLog;
	protected Exception exception;
	
	protected SimpleConverter(TrackerManager trackerManager) {
		this.trackerManager = Objects.requireNonNull(trackerManager);
	}
	
	/** Throws if the command is not of the type of this converter, otherwise returns it. */
	protected abstract ConversionCommand checkCommand(ConversionCommand command);
	protected abstract ConversionCommand.Builder builder(ConversionCommand command);
	protected abstract ReadOnlyProcess createProcess(Consumer<String> listener);
	protected abstract ConversionTracker createTracker(ConversionCommand altered);
	/** Called for every line of the output of the process, after it is logged. */
	protected abstract void handleOutput(String line);
	protected abstract String logPrefix();
	/** The log path may be null. */
	protected abstract String failureMessage(int exitCode, Path log);
	
	protected boolean isSuccess(int exitCode) {
		return exitCode == 0;
	}
	
	/** Releases the resources of the converter, called when the converter is stopped. */
	protected void dispose() {
		// Nothing to do by default
	}
	
	protected ConversionCommand alterOutputs(ConversionCommand command) {
		ConversionCommand.Builder builder = builder(command);
		
		List<Output> newOutputs = command.outputs().stream()
			.map((output) -> {
				Utils.OfPath.Info info = Utils.OfPath.info(output.path());
				String newName = info.fileName() + ".convert." + info.extension();
				Path newPath = output.path().resolveSibling(newName);
				return Output.of(newPath, output.format(), output.options());
			})
			.collect(Collectors.toList());
		
		builder.removeOutputs(command.outputs());
		builder.addOutputs(newOutputs);
		
		return builder.build();
	}
	
	protected void log(String... parts) {
		if(writerLog == null) {
			return;
		}
		
		try {
			for(String part : parts) {
				writerLog.write(part);
			}
			
			writerLog.write('\n');
		} catch(IOException ex) {
			// Ignore
		}
	}
	
	protected void closeLog() {
		try {
			BufferedWriter writer = writerLog;
			writerLog = null;
			
			if(writer != null) {
				writer.close();
			}
			
			if(logPath != null) {
				NIO.deleteFile(logPath);
			}
		} catch(IOException ex) {
			// Ignore
		}
	}
	
	/** Deletes the files of a conversion that was stopped. */
	protected void discardPartial() {
		closeLog();
		
		if(altered != null) {
			for(Output output : altered.outputs()) {
				Ignore.callVoid(() -> NIO.deleteFile(output.path()));
			}
		}
	}
	
	private final void onOutput(String line) {
		log(line); // Always log the line
		handleOutput(line);
	}
	
	protected int doConversion(ConversionCommand command) throws Exception {
		process = createProcess(this::onOutput);
		
		if(process == null) {
			throw new IllegalStateException("Unable to create conversion process.");
		}
		
		Path dir = command.outputs().get(0).path().getParent();
		String cmd = command.string();
		log(cmd); // Always log the line
		process.execute(cmd, dir);
		
		return process.waitFor();
	}
	
	protected void doStart() throws Exception {
		state.set(TaskStates.RUNNING);
		
		altered = alterOutputs(command);
		logPath = null;
		
		trackerManager.tracker(createTracker(altered));
		
		for(Output output : command.outputs()) {
			NIO.deleteFile(output.path());
			NIO.createFile(output.path());
		}
		
		try {
			Path uniquePath = NIO.uniqueFile(logPrefix(), ".log");
			writerLog = Files.newBufferedWriter(
				uniquePath,
				StandardOpenOption.CREATE, StandardOpenOption.WRITE
			);
			logPath = uniquePath;
		} catch(IOException ex) {
			// Ignore
		}
		
		int exitCode = doConversion(altered);
		
		if(isStopped()) {
			return; // The partial files are discarded in start()
		}
		
		if(!isSuccess(exitCode)) {
			throw new IllegalStateException(failureMessage(exitCode, logPath));
		}
		
		closeLog();
		
		for(Pair<Output, Output> pair : Utils.zipIterable(
			command.outputs().stream(),
			altered.outputs().stream(),
			Pair::new
		)) {
			NIO.moveForce(pair.b.path(), pair.a.path());
		}
	}
	
	protected void doStop(int stopState) throws Exception {
		if(isStopped() || isDone()) {
			return;
		}
		
		state.unset(TaskStates.RUNNING);
		state.unset(TaskStates.PAUSED);
		
		state.set(stopState);
		
		if(process != null) {
			// Kill the process first, since closing it waits until the process ends on its own
			Process p = process.process();
			
			if(p != null) {
				p.destroyForcibly();
			}
			
			process.close();
		}
		
		if(writerLog != null) {
			writerLog.close();
			writerLog = null;
		}
		
		dispose();
	}
	
	@Override
	public void start(ConversionCommand command) throws Exception {
		this.command = checkCommand(command);
		state.clear(TaskStates.STARTED);
		
		try {
			eventRegistry.call(ConversionEvent.BEGIN, this);
			doStart();
		} catch(Exception ex) {
			exception = ex;
			state.set(TaskStates.ERROR);
			eventRegistry.call(ConversionEvent.ERROR, this);
			throw ex; // Propagate the error
		} finally {
			doStop(TaskStates.DONE);
			
			if(isStopped()) {
				discardPartial();
			} else if(isDone() && !isError()) {
				// Delete input files if and only if the conversion is successfully done
				for(Input input : command.inputs()) {
					Ignore.callVoid(() -> NIO.deleteFile(input.path()));
				}
			}
			
			eventRegistry.call(ConversionEvent.END, this);
		}
	}
	
	@Override
	public void pause() {
		if(!isStarted() || isPaused() || isStopped() || isDone()) {
			return;
		}
		
		state.set(TaskStates.PAUSED);
		state.unset(TaskStates.RUNNING);
		
		if(process != null) {
			ProcessUtils.pause(process.process());
		}
		
		eventRegistry.call(ConversionEvent.PAUSE, this);
	}
	
	@Override
	public void resume() {
		if(!isStarted() || !isPaused() || isStopped() || isDone()) {
			return;
		}
		
		state.unset(TaskStates.PAUSED);
		state.set(TaskStates.RUNNING);
		
		if(process != null) {
			ProcessUtils.resume(process.process());
		}
		
		eventRegistry.call(ConversionEvent.RESUME, this);
	}
	
	@Override
	public void stop() throws Exception {
		if(!isStarted() || isStopped() || isDone()) {
			return;
		}
		
		doStop(TaskStates.STOPPED);
	}
	
	@Override
	public final boolean isRunning() {
		return state.is(TaskStates.RUNNING);
	}
	
	@Override
	public final boolean isDone() {
		return state.is(TaskStates.DONE);
	}
	
	@Override
	public final boolean isStarted() {
		return state.is(TaskStates.STARTED);
	}
	
	@Override
	public final boolean isPaused() {
		return state.is(TaskStates.PAUSED);
	}
	
	@Override
	public final boolean isStopped() {
		return state.is(TaskStates.STOPPED);
	}
	
	@Override
	public boolean isError() {
		return state.is(TaskStates.ERROR);
	}
	
	@Override
	public void close() throws Exception {
		stop();
	}
	
	@Override
	public <V> void addEventListener(Event<? extends ConversionEvent, V> event, Listener<V> listener) {
		eventRegistry.add(event, listener);
	}
	
	@Override
	public <V> void removeEventListener(Event<? extends ConversionEvent, V> event, Listener<V> listener) {
		eventRegistry.remove(event, listener);
	}
	
	@Override
	public TrackerManager trackerManager() {
		return trackerManager;
	}
	
	@Override
	public ConversionCommand command() {
		return command;
	}
	
	@Override
	public Exception exception() {
		return exception;
	}
}
