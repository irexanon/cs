package black.android.os;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRBuild {
  public static BuildStatic getWithException() {
    return CloneReflection.create(BuildStatic.class, null, true);
  }

  public static BuildStatic get() {
    return CloneReflection.create(BuildStatic.class, null, false);
  }

  public static BuildContext getWithException(final Object caller) {
    return CloneReflection.create(BuildContext.class, caller, true);
  }

  public static BuildContext get(final Object caller) {
    return CloneReflection.create(BuildContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(BuildContext.class);
  }
}
