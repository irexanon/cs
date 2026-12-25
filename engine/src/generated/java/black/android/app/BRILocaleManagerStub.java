package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRILocaleManagerStub {
  public static ILocaleManagerStubStatic getWithException() {
    return CloneReflection.create(ILocaleManagerStubStatic.class, null, true);
  }

  public static ILocaleManagerStubStatic get() {
    return CloneReflection.create(ILocaleManagerStubStatic.class, null, false);
  }

  public static ILocaleManagerStubContext getWithException(final Object caller) {
    return CloneReflection.create(ILocaleManagerStubContext.class, caller, true);
  }

  public static ILocaleManagerStubContext get(final Object caller) {
    return CloneReflection.create(ILocaleManagerStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ILocaleManagerStubContext.class);
  }
}
