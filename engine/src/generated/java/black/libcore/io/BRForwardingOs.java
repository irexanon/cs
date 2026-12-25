package black.libcore.io;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRForwardingOs {
  public static ForwardingOsStatic getWithException() {
    return CloneReflection.create(ForwardingOsStatic.class, null, true);
  }

  public static ForwardingOsStatic get() {
    return CloneReflection.create(ForwardingOsStatic.class, null, false);
  }

  public static ForwardingOsContext getWithException(final Object caller) {
    return CloneReflection.create(ForwardingOsContext.class, caller, true);
  }

  public static ForwardingOsContext get(final Object caller) {
    return CloneReflection.create(ForwardingOsContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ForwardingOsContext.class);
  }
}
