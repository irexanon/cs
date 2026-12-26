package black.com.android.internal.os;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIDropBoxManagerService {
  public static IDropBoxManagerServiceStatic getWithException() {
    return CloneReflection.create(IDropBoxManagerServiceStatic.class, null, true);
  }

  public static IDropBoxManagerServiceStatic get() {
    return CloneReflection.create(IDropBoxManagerServiceStatic.class, null, false);
  }

  public static IDropBoxManagerServiceContext getWithException(final Object caller) {
    return CloneReflection.create(IDropBoxManagerServiceContext.class, caller, true);
  }

  public static IDropBoxManagerServiceContext get(final Object caller) {
    return CloneReflection.create(IDropBoxManagerServiceContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IDropBoxManagerServiceContext.class);
  }
}
