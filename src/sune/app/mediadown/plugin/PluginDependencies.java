package sune.app.mediadown.plugin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.PriorityQueue;
import java.util.function.Function;
import java.util.regex.Matcher;

import sune.app.mediadown.update.Version;
import sune.app.mediadown.util.Regex;

/** @since 00.02.09 */
// Package-private
final class PluginDependencies {
	
	private static final Regex REGEX_DEPENDENCY = Regex.of(
		"^\\s*([^<>=\\s]+)\\s*(?:(<=|>=|=)\\s*(\\S+))?\\s*$"
	);
	
	// Forbid anyone to create an instance of this class
	private PluginDependencies() {
	}
	
	/**
	 * Orders the items so that each item comes after all of its dependencies that are
	 * present in the items. Otherwise, the original order is preserved as much as possible.
	 * Items that are part of a circular dependency are put at the end in their original order.
	 */
	public static final <T> List<T> sort(
		List<T> items,
		Function<T, String> name,
		Function<T, Collection<String>> dependencyNames
	) {
		int count = items.size();
		int[] pending = new int[count]; // Number of unresolved dependencies
		
		@SuppressWarnings("unchecked")
		List<Integer>[] dependents = new List[count];
		Arrays.setAll(dependents, (i) -> new ArrayList<>());
		
		// Edge j -> i: item i requires item j
		for(int i = 0; i < count; ++i) {
			Collection<String> names = dependencyNames.apply(items.get(i));
			
			for(int j = 0; j < count; ++j) {
				if(names.contains(name.apply(items.get(j)))) {
					dependents[j].add(i);
					++pending[i];
				}
			}
		}
		
		// Always take the earliest ready item to keep the original order ("best effort")
		PriorityQueue<Integer> ready = new PriorityQueue<>();
		
		for(int i = 0; i < count; ++i) {
			if(pending[i] == 0) {
				ready.add(i);
			}
		}
		
		List<T> sorted = new ArrayList<>(count);
		
		while(!ready.isEmpty()) {
			int i = ready.poll();
			sorted.add(items.get(i));
			pending[i] = -1;
			
			for(int dependent : dependents[i]) {
				if(--pending[dependent] == 0) {
					ready.add(dependent);
				}
			}
		}
		
		// The rest is part of, or depends on, a circular dependency
		for(int i = 0; i < count; ++i) {
			if(pending[i] > 0) {
				sorted.add(items.get(i));
			}
		}
		
		return sorted;
	}
	
	/** Returns the name of the required plugin, or null if the specification is malformed. */
	public static final String nameOf(String specification) {
		Matcher matcher = REGEX_DEPENDENCY.matcher(specification);
		return matcher.matches() ? matcher.group(1) : null;
	}
	
	public static final List<Dependency> parse(String[] specifications) {
		List<Dependency> dependencies = new ArrayList<>(specifications.length);
		
		for(String specification : specifications) {
			dependencies.add(Dependency.parse(specification));
		}
		
		return dependencies;
	}
	
	static enum Operator {
		
		LESS_OR_EQUAL("<="), EQUAL("="), GREATER_OR_EQUAL(">=");
		
		private final String symbol;
		
		private Operator(String symbol) {
			this.symbol = symbol;
		}
		
		public static final Operator of(String symbol) {
			for(Operator operator : values()) {
				if(operator.symbol.equals(symbol)) {
					return operator;
				}
			}
			
			throw new IllegalArgumentException("Invalid operator: " + symbol);
		}
		
		public final boolean test(int comparison) {
			switch(this) {
				case LESS_OR_EQUAL:    return comparison <= 0;
				case EQUAL:            return comparison == 0;
				case GREATER_OR_EQUAL: return comparison >= 0;
				default:               throw new IllegalStateException();
			}
		}
		
		public final String symbol() {
			return symbol;
		}
	}
	
	static final class Dependency {
		
		private final String name;
		private final Operator operator;
		private final Version version;
		
		private Dependency(String name, Operator operator, Version version) {
			this.name = name;
			this.operator = operator;
			this.version = version;
		}
		
		public static final Dependency parse(String specification) {
			Matcher matcher = REGEX_DEPENDENCY.matcher(specification);
			
			if(!matcher.matches()) {
				throw new IllegalArgumentException("Invalid dependency: " + specification);
			}
			
			String symbol = matcher.group(2);
			
			if(symbol == null) {
				// Only the name is given, any version is accepted
				return new Dependency(matcher.group(1), Operator.GREATER_OR_EQUAL, Version.ZERO);
			}
			
			Version version = Version.of(matcher.group(3));
			
			if(version == Version.UNKNOWN) {
				throw new IllegalArgumentException("Invalid dependency version: " + specification);
			}
			
			return new Dependency(matcher.group(1), Operator.of(symbol), version);
		}
		
		public final boolean matches(Version other) {
			return operator.test(other.compareTo(version));
		}
		
		public final String name() {
			return name;
		}
		
		@Override
		public final String toString() {
			return name + operator.symbol() + version.string();
		}
	}
}
