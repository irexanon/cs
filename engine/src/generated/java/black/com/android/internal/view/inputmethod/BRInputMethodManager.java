package black.com.android.internal.view.inputmethod;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRInputMethodManager {
  public static InputMethodManagerStatic getWithException() {
    return CloneReflection.create(InputMethodManagerStatic.class, null, true);
  }

  public static InputMethodManagerStatic get() {
    return CloneReflection.create(InputMethodManagerStatic.class, null, false);
  }

  public static InputMethodManagerContext getWithException(final Object caller) {
    return CloneReflection.create(InputMethodManagerContext.class, caller, true);
  }

  public static InputMethodManagerContext get(final Object caller) {
    return CloneReflection.create(InputMethodManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(InputMethodManagerContext.class);
  }
}
