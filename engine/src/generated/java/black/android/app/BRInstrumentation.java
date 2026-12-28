package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRInstrumentation {
  public static InstrumentationStatic getWithException() {
    return CloneReflection.create(InstrumentationStatic.class, null, true);
  }

  public static InstrumentationStatic get() {
    return CloneReflection.create(InstrumentationStatic.class, null, false);
  }

  public static InstrumentationContext getWithException(final Object caller) {
    return CloneReflection.create(InstrumentationContext.class, caller, true);
  }

  public static InstrumentationContext get(final Object caller) {
    return CloneReflection.create(InstrumentationContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(InstrumentationContext.class);
  }
}
