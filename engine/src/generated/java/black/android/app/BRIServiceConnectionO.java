package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIServiceConnectionO {
  public static IServiceConnectionOStatic getWithException() {
    return CloneReflection.create(IServiceConnectionOStatic.class, null, true);
  }

  public static IServiceConnectionOStatic get() {
    return CloneReflection.create(IServiceConnectionOStatic.class, null, false);
  }

  public static IServiceConnectionOContext getWithException(final Object caller) {
    return CloneReflection.create(IServiceConnectionOContext.class, caller, true);
  }

  public static IServiceConnectionOContext get(final Object caller) {
    return CloneReflection.create(IServiceConnectionOContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IServiceConnectionOContext.class);
  }
}
