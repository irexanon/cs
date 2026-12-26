package black.com.android.internal.content;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRNativeLibraryHelperHandle {
  public static NativeLibraryHelperHandleStatic getWithException() {
    return CloneReflection.create(NativeLibraryHelperHandleStatic.class, null, true);
  }

  public static NativeLibraryHelperHandleStatic get() {
    return CloneReflection.create(NativeLibraryHelperHandleStatic.class, null, false);
  }

  public static NativeLibraryHelperHandleContext getWithException(final Object caller) {
    return CloneReflection.create(NativeLibraryHelperHandleContext.class, caller, true);
  }

  public static NativeLibraryHelperHandleContext get(final Object caller) {
    return CloneReflection.create(NativeLibraryHelperHandleContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(NativeLibraryHelperHandleContext.class);
  }
}
