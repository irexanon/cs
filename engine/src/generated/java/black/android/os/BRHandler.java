package black.android.os;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRHandler {
  public static HandlerStatic getWithException() {
    return CloneReflection.create(HandlerStatic.class, null, true);
  }

  public static HandlerStatic get() {
    return CloneReflection.create(HandlerStatic.class, null, false);
  }

  public static HandlerContext getWithException(final Object caller) {
    return CloneReflection.create(HandlerContext.class, caller, true);
  }

  public static HandlerContext get(final Object caller) {
    return CloneReflection.create(HandlerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(HandlerContext.class);
  }
}
