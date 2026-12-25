package black.android.util;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRSingleton {
  public static SingletonStatic getWithException() {
    return CloneReflection.create(SingletonStatic.class, null, true);
  }

  public static SingletonStatic get() {
    return CloneReflection.create(SingletonStatic.class, null, false);
  }

  public static SingletonContext getWithException(final Object caller) {
    return CloneReflection.create(SingletonContext.class, caller, true);
  }

  public static SingletonContext get(final Object caller) {
    return CloneReflection.create(SingletonContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(SingletonContext.class);
  }
}
