package black.com.android.internal;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRRstyleable {
  public static RstyleableStatic getWithException() {
    return CloneReflection.create(RstyleableStatic.class, null, true);
  }

  public static RstyleableStatic get() {
    return CloneReflection.create(RstyleableStatic.class, null, false);
  }

  public static RstyleableContext getWithException(final Object caller) {
    return CloneReflection.create(RstyleableContext.class, caller, true);
  }

  public static RstyleableContext get(final Object caller) {
    return CloneReflection.create(RstyleableContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(RstyleableContext.class);
  }
}
