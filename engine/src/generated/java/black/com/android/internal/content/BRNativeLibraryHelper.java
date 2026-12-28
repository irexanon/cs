package black.com.android.internal.content;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRNativeLibraryHelper {
  public static NativeLibraryHelperStatic getWithException() {
    return CloneReflection.create(NativeLibraryHelperStatic.class, null, true);
  }

  public static NativeLibraryHelperStatic get() {
    return CloneReflection.create(NativeLibraryHelperStatic.class, null, false);
  }

  public static NativeLibraryHelperContext getWithException(final Object caller) {
    return CloneReflection.create(NativeLibraryHelperContext.class, caller, true);
  }

  public static NativeLibraryHelperContext get(final Object caller) {
    return CloneReflection.create(NativeLibraryHelperContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(NativeLibraryHelperContext.class);
  }
}
