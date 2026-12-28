package black.android.content;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRClipboardManager {
  public static ClipboardManagerStatic getWithException() {
    return CloneReflection.create(ClipboardManagerStatic.class, null, true);
  }

  public static ClipboardManagerStatic get() {
    return CloneReflection.create(ClipboardManagerStatic.class, null, false);
  }

  public static ClipboardManagerContext getWithException(final Object caller) {
    return CloneReflection.create(ClipboardManagerContext.class, caller, true);
  }

  public static ClipboardManagerContext get(final Object caller) {
    return CloneReflection.create(ClipboardManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ClipboardManagerContext.class);
  }
}
