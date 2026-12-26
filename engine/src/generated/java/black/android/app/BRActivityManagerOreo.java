package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRActivityManagerOreo {
  public static ActivityManagerOreoStatic getWithException() {
    return CloneReflection.create(ActivityManagerOreoStatic.class, null, true);
  }

  public static ActivityManagerOreoStatic get() {
    return CloneReflection.create(ActivityManagerOreoStatic.class, null, false);
  }

  public static ActivityManagerOreoContext getWithException(final Object caller) {
    return CloneReflection.create(ActivityManagerOreoContext.class, caller, true);
  }

  public static ActivityManagerOreoContext get(final Object caller) {
    return CloneReflection.create(ActivityManagerOreoContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ActivityManagerOreoContext.class);
  }
}
