package black.com.android.internal.view;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIInputMethodManager {
  public static IInputMethodManagerStatic getWithException() {
    return CloneReflection.create(IInputMethodManagerStatic.class, null, true);
  }

  public static IInputMethodManagerStatic get() {
    return CloneReflection.create(IInputMethodManagerStatic.class, null, false);
  }

  public static IInputMethodManagerContext getWithException(final Object caller) {
    return CloneReflection.create(IInputMethodManagerContext.class, caller, true);
  }

  public static IInputMethodManagerContext get(final Object caller) {
    return CloneReflection.create(IInputMethodManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IInputMethodManagerContext.class);
  }
}
