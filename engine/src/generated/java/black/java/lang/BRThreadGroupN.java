package black.java.lang;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRThreadGroupN {
  public static ThreadGroupNStatic getWithException() {
    return CloneReflection.create(ThreadGroupNStatic.class, null, true);
  }

  public static ThreadGroupNStatic get() {
    return CloneReflection.create(ThreadGroupNStatic.class, null, false);
  }

  public static ThreadGroupNContext getWithException(final Object caller) {
    return CloneReflection.create(ThreadGroupNContext.class, caller, true);
  }

  public static ThreadGroupNContext get(final Object caller) {
    return CloneReflection.create(ThreadGroupNContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ThreadGroupNContext.class);
  }
}
