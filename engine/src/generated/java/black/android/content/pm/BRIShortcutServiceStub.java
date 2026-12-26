package black.android.content.pm;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIShortcutServiceStub {
  public static IShortcutServiceStubStatic getWithException() {
    return CloneReflection.create(IShortcutServiceStubStatic.class, null, true);
  }

  public static IShortcutServiceStubStatic get() {
    return CloneReflection.create(IShortcutServiceStubStatic.class, null, false);
  }

  public static IShortcutServiceStubContext getWithException(final Object caller) {
    return CloneReflection.create(IShortcutServiceStubContext.class, caller, true);
  }

  public static IShortcutServiceStubContext get(final Object caller) {
    return CloneReflection.create(IShortcutServiceStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IShortcutServiceStubContext.class);
  }
}
