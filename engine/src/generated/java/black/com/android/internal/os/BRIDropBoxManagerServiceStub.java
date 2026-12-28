package black.com.android.internal.os;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIDropBoxManagerServiceStub {
  public static IDropBoxManagerServiceStubStatic getWithException() {
    return CloneReflection.create(IDropBoxManagerServiceStubStatic.class, null, true);
  }

  public static IDropBoxManagerServiceStubStatic get() {
    return CloneReflection.create(IDropBoxManagerServiceStubStatic.class, null, false);
  }

  public static IDropBoxManagerServiceStubContext getWithException(final Object caller) {
    return CloneReflection.create(IDropBoxManagerServiceStubContext.class, caller, true);
  }

  public static IDropBoxManagerServiceStubContext get(final Object caller) {
    return CloneReflection.create(IDropBoxManagerServiceStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IDropBoxManagerServiceStubContext.class);
  }
}
