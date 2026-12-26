package black.android.location;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRILocationListener {
  public static ILocationListenerStatic getWithException() {
    return CloneReflection.create(ILocationListenerStatic.class, null, true);
  }

  public static ILocationListenerStatic get() {
    return CloneReflection.create(ILocationListenerStatic.class, null, false);
  }

  public static ILocationListenerContext getWithException(final Object caller) {
    return CloneReflection.create(ILocationListenerContext.class, caller, true);
  }

  public static ILocationListenerContext get(final Object caller) {
    return CloneReflection.create(ILocationListenerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ILocationListenerContext.class);
  }
}
