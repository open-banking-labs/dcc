package cn.org.openbanking.dcc.metaref;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** An anchor to a platform-owned entity/field; never a copy of its description or constraints. */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.FIELD})
public @interface MetaRef {

    String entityCode() default "";

    String version() default "";

    /** Only meaningful on a field; class-level anchors ignore it. */
    String fieldCode() default "";
}
