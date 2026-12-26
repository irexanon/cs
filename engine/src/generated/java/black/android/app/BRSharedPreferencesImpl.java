package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRSharedPreferencesImpl {
  public static SharedPreferencesImplStatic getWithException() {
    return CloneReflection.create(SharedPreferencesImplStatic.class, null, true);
  }

  public static SharedPreferencesImplStatic get() {
    return CloneReflection.create(SharedPreferencesImplStatic.class, null, false);
  }

  public static SharedPreferencesImplContext getWithException(final Object caller) {
    return CloneReflection.create(SharedPreferencesImplContext.class, caller, true);
  }

  public static SharedPreferencesImplContext get(final Object caller) {
    return CloneReflection.create(SharedPreferencesImplContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(SharedPreferencesImplContext.class);
  }
}
