package sune.app.mediadown.mkvmerge;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import sune.api.process.Processes;
import sune.api.process.ReadOnlyProcess;
import sune.app.mediadown.conversion.AbstractConversionProvider;
import sune.app.mediadown.conversion.ConversionCommand;
import sune.app.mediadown.conversion.ConversionCommand.Input;
import sune.app.mediadown.conversion.ConversionCommand.Option;
import sune.app.mediadown.conversion.ConversionCommand.Output;
import sune.app.mediadown.conversion.ConversionFormat;
import sune.app.mediadown.conversion.ConversionMedia;
import sune.app.mediadown.entity.Converter;
import sune.app.mediadown.event.tracker.TrackerManager;
import sune.app.mediadown.media.Media;
import sune.app.mediadown.media.MediaFormat;
import sune.app.mediadown.media.MediaType;
import sune.app.mediadown.media.ResolvedMedia;
import sune.app.mediadown.os.OS;
import sune.app.mediadown.util.Metadata;
import sune.app.mediadown.util.NIO;
import sune.app.mediadown.util.Regex;

/** @since 00.02.09 */
public final class MkvMerge {
	
	private static Path path;
	
	// Forbid anyone to create an instance of this class
	private MkvMerge() {
	}
	
	private static final Path ensureBinary() {
		if(path == null) {
			path = NIO.localPath("resources/binary", OS.current().executableFileName("mkvmerge"));

			if(!NIO.isRegularFile(path)) {
				throw new IllegalStateException(String.format(
					"mkvmerge was not found at %s. It is downloaded on startup when mkvmerge is the "
						+ "conversion provider, so restart the application.",
					path.toAbsolutePath()
				));
			}
		}

		return path;
	}
	
	public static final Path path() {
		return ensureBinary();
	}
	
	public static final ReadOnlyProcess createSynchronousProcess() {
		return Processes.createSynchronous(path());
	}
	
	public static final ReadOnlyProcess createAsynchronousProcess(Consumer<String> listener) {
		return Processes.createAsynchronous(path(), listener);
	}
	
	private static final class Formats {
		
		// Forbid anyone to create an instance of this class
		private Formats() {
		}
		
		private static final class MKV extends ConversionFormat {
			
			public MKV() {
				super(MediaFormat.MKV);
			}
			
			private static final boolean isAudioSeparated(Media root) {
				return !root.format().is(MediaFormat.M3U8)
							&& Media.findOfType(root, MediaType.AUDIO) != null;
			}
			
			@Override
			public void from(Media media, int index, Input.Builder input, Output.Builder output) {
				MediaType type = media.type();
				
				if(type.is(MediaType.VIDEO)) {
					// Do not duplicate the audio when it is also present as a separate input
					if(isAudioSeparated(Media.root(media))) {
						input.addOptions(Options.noAudio());
					}
				} else if(type.is(MediaType.AUDIO)) {
					input.addOptions(Options.noVideo());
				} else {
					throw new IllegalStateException("Type not supported: " + type);
				}
			}
		}
	}
	
	public static final class Provider extends AbstractConversionProvider {
		
		public static final String NAME = "mkvmerge";
		
		// Allow instantiation outside of this class
		Provider() {
			register(new Formats.MKV());
		}
		
		@Override
		public Converter createConverter(TrackerManager trackerManager) {
			return new MkvMergeConverter(trackerManager);
		}
		
		@Override
		public ConversionCommand createCommand(List<ConversionMedia> inputs, ResolvedMedia output) {
			if(output == null) {
				throw new IllegalArgumentException("Output cannot be null.");
			}
			
			if(inputs == null || inputs.isEmpty()) {
				throw new IllegalArgumentException("Inputs cannot be neither null nor empty.");
			}
			
			MediaFormat formatOutput = output.configuration().outputFormat();
			ConversionFormat format = formatOf(formatOutput);
			
			if(format == null) {
				throw new IllegalStateException(String.format(
					"Unable to create mkvmerge command: output=%s. Only %s is supported.",
					formatOutput, MediaFormat.MKV
				));
			}
			
			Command.Builder command = Command.builder();
			Output.Builder out = Output.ofMutable(output.path());
			
			for(int i = 0, l = inputs.size(); i < l; ++i) {
				ConversionMedia input = inputs.get(i);
				Input.Builder in = Input.ofMutable(input.path());
				format.from(input.media(), i, in, out);
				command.addInputs(in.asFormat(input.media().format()));
			}
			
			command.addOutputs(out.asFormat(formatOutput));
			
			return command.build();
		}
		
		@Override
		public String name() {
			return NAME;
		}
	}
	
	public static final class Command extends ConversionCommand {
		
		private static final Regex REGEX_NEEDS_QUOTES = Regex.of("[\\s\"']");
		private static final Regex REGEX_ESCAPE = Regex.of("\"");
		
		private List<String> arguments;
		private String string;
		
		protected Command(List<Input> inputs, List<Output> outputs, List<Option> options, Metadata metadata) {
			super(inputs, outputs, options, metadata);
		}
		
		public static final Builder builder() {
			return new Builder();
		}
		
		public static final Builder builder(Command command) {
			return new Builder(command);
		}
		
		private static final void addOption(List<String> arguments, Option option) {
			arguments.add((option.isLong() ? "--" : "-") + option.name());
			
			if(option.hasValue()) {
				arguments.add(option.value());
			}
		}
		
		private static final String quoted(String argument) {
			return REGEX_NEEDS_QUOTES.matcher(argument).find()
						? '"' + REGEX_ESCAPE.replaceAll(argument, Regex.quoteReplacement("\\\"")) + '"'
						: argument;
		}
		
		private final List<String> construct() {
			List<String> args = new ArrayList<>();
			args.add("--gui-mode");
			
			for(Option option : options) {
				addOption(args, option);
			}
			
			args.add("-o");
			args.add(outputs.get(0).path().toAbsolutePath().toString());
			
			for(Input input : inputs) {
				for(Option option : input.options()) {
					addOption(args, option);
				}
				
				args.add(input.path().toAbsolutePath().toString());
			}
			
			return List.copyOf(args);
		}
		
		/** The arguments of the command, neither quoted nor escaped. */
		public List<String> arguments() {
			return arguments == null ? (arguments = construct()) : arguments;
		}
		
		@Override
		public String string() {
			return string == null
						? (string = arguments().stream().map(Command::quoted).collect(Collectors.joining(" ")))
						: string;
		}
		
		public static final class Builder extends ConversionCommand.Builder {
			
			private Builder() {
			}
			
			private Builder(Command command) {
				inputs.addAll(command.inputs);
				outputs.addAll(command.outputs);
				options.addAll(command.options);
				metadata.setAll(command.metadata);
			}
			
			@Override
			public Command build() {
				if(inputs.isEmpty()) {
					throw new IllegalArgumentException("No inputs");
				}
				
				if(outputs.size() != 1) {
					throw new IllegalArgumentException("Exactly one output is required");
				}
				
				return new Command(List.copyOf(inputs), List.copyOf(outputs), List.copyOf(options), metadata.seal());
			}
		}
	}
	
	public static final class Options {
		
		private static Option NO_AUDIO;
		private static Option NO_VIDEO;
		
		// Forbid anyone to create an instance of this class
		private Options() {
		}
		
		public static final Option noAudio() {
			return NO_AUDIO == null
						? NO_AUDIO = Option.ofLong("no-audio")
						: NO_AUDIO;
		}
		
		public static final Option noVideo() {
			return NO_VIDEO == null
						? NO_VIDEO = Option.ofLong("no-video")
						: NO_VIDEO;
		}
	}
}
