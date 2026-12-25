package black.android.widget;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRToast {
  public static ToastStatic getWithException() {
    return CloneReflection.create(ToastStatic.class, null, true);
  }

  public static ToastStatic get() {
    return CloneReflection.create(ToastStatic.class, null, false);
  }

  public static ToastContext getWithException(final Object caller) {
    return CloneReflection.create(ToastContext.class, caller, true);
  }

  public static ToastContext get(final Object caller) {
    return CloneReflection.create(ToastContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ToastContext.class);
  }
}
