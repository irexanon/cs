package black.android.content;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRClipboardManagerOreo {
  public static ClipboardManagerOreoStatic getWithException() {
    return CloneReflection.create(ClipboardManagerOreoStatic.class, null, true);
  }

  public static ClipboardManagerOreoStatic get() {
    return CloneReflection.create(ClipboardManagerOreoStatic.class, null, false);
  }

  public static ClipboardManagerOreoContext getWithException(final Object caller) {
    return CloneReflection.create(ClipboardManagerOreoContext.class, caller, true);
  }

  public static ClipboardManagerOreoContext get(final Object caller) {
    return CloneReflection.create(ClipboardManagerOreoContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ClipboardManagerOreoContext.class);
  }
}
