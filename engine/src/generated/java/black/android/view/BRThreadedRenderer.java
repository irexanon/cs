package black.android.view;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRThreadedRenderer {
  public static ThreadedRendererStatic getWithException() {
    return CloneReflection.create(ThreadedRendererStatic.class, null, true);
  }

  public static ThreadedRendererStatic get() {
    return CloneReflection.create(ThreadedRendererStatic.class, null, false);
  }

  public static ThreadedRendererContext getWithException(final Object caller) {
    return CloneReflection.create(ThreadedRendererContext.class, caller, true);
  }

  public static ThreadedRendererContext get(final Object caller) {
    return CloneReflection.create(ThreadedRendererContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ThreadedRendererContext.class);
  }
}
