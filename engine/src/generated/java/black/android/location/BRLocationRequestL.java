package black.android.location;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRLocationRequestL {
  public static LocationRequestLStatic getWithException() {
    return CloneReflection.create(LocationRequestLStatic.class, null, true);
  }

  public static LocationRequestLStatic get() {
    return CloneReflection.create(LocationRequestLStatic.class, null, false);
  }

  public static LocationRequestLContext getWithException(final Object caller) {
    return CloneReflection.create(LocationRequestLContext.class, caller, true);
  }

  public static LocationRequestLContext get(final Object caller) {
    return CloneReflection.create(LocationRequestLContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(LocationRequestLContext.class);
  }
}
