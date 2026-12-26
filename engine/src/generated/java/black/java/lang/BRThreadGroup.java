package black.java.lang;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRThreadGroup {
  public static ThreadGroupStatic getWithException() {
    return CloneReflection.create(ThreadGroupStatic.class, null, true);
  }

  public static ThreadGroupStatic get() {
    return CloneReflection.create(ThreadGroupStatic.class, null, false);
  }

  public static ThreadGroupContext getWithException(final Object caller) {
    return CloneReflection.create(ThreadGroupContext.class, caller, true);
  }

  public static ThreadGroupContext get(final Object caller) {
    return CloneReflection.create(ThreadGroupContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ThreadGroupContext.class);
  }
}
