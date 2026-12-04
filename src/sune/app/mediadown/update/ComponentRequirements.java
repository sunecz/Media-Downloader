package sune.app.mediadown.update;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BooleanSupplier;

/** @since 00.02.09 */
public final class ComponentRequirements {
	
	private final Map<String, BooleanSupplier> optional = new LinkedHashMap<>();
	
	public ComponentRequirements optional(String component, BooleanSupplier needed) {
		optional.put(Objects.requireNonNull(component), Objects.requireNonNull(needed));
		return this;
	}
	
	public Set<String> skipped() {
		Set<String> skipped = new TreeSet<>();
		
		for(Map.Entry<String, BooleanSupplier> entry : optional.entrySet()) {
			if(!entry.getValue().getAsBoolean()) {
				skipped.add(entry.getKey());
			}
		}
		
		return skipped;
	}
}
