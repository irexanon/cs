package black.android.view;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIWindowManagerStub {
  public static IWindowManagerStubStatic getWithException() {
    return CloneReflection.create(IWindowManagerStubStatic.class, null, true);
  }

  public static IWindowManagerStubStatic get() {
    return CloneReflection.create(IWindowManagerStubStatic.class, null, false);
  }

  public static IWindowManagerStubContext getWithException(final Object caller) {
    return CloneReflection.create(IWindowManagerStubContext.class, caller, true);
  }

  public static IWindowManagerStubContext get(final Object caller) {
    return CloneReflection.create(IWindowManagerStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IWindowManagerStubContext.class);
  }
}
