package black.android.app.servertransaction;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRActivityResultItem {
  public static ActivityResultItemStatic getWithException() {
    return CloneReflection.create(ActivityResultItemStatic.class, null, true);
  }

  public static ActivityResultItemStatic get() {
    return CloneReflection.create(ActivityResultItemStatic.class, null, false);
  }

  public static ActivityResultItemContext getWithException(final Object caller) {
    return CloneReflection.create(ActivityResultItemContext.class, caller, true);
  }

  public static ActivityResultItemContext get(final Object caller) {
    return CloneReflection.create(ActivityResultItemContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ActivityResultItemContext.class);
  }
}
