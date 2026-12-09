package sune.app.mediadown.plugin;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Plugin {
	
	// General properties
	String name();
	String title();
	String version();
	String author();
	/** @since 00.02.02 */
	String moduleName() default "";
	/**
	 * Required plugins in the format {@code <name>[<OP><version>]}, where {@code <OP>} is one of
	 * {@code <=}, {@code =}, {@code >=}, e.g. {@code plugin.example>=1.2.0}. If the operator
	 * and version are omitted, {@code >=0.0.0} is assumed (any version).
	 * @since 00.02.09
	 */
	String[] dependencies() default {};
	// Miscellaneous properties
	String url() default "";
	String icon() default "";
}