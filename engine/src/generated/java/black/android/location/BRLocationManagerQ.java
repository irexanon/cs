package black.android.location;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRLocationManagerQ {
  public static LocationManagerQStatic getWithException() {
    return CloneReflection.create(LocationManagerQStatic.class, null, true);
  }

  public static LocationManagerQStatic get() {
    return CloneReflection.create(LocationManagerQStatic.class, null, false);
  }

  public static LocationManagerQContext getWithException(final Object caller) {
    return CloneReflection.create(LocationManagerQContext.class, caller, true);
  }

  public static LocationManagerQContext get(final Object caller) {
    return CloneReflection.create(LocationManagerQContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(LocationManagerQContext.class);
  }
}
