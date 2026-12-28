package black.android.app.usage;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIStorageStatsManagerStub {
  public static IStorageStatsManagerStubStatic getWithException() {
    return CloneReflection.create(IStorageStatsManagerStubStatic.class, null, true);
  }

  public static IStorageStatsManagerStubStatic get() {
    return CloneReflection.create(IStorageStatsManagerStubStatic.class, null, false);
  }

  public static IStorageStatsManagerStubContext getWithException(final Object caller) {
    return CloneReflection.create(IStorageStatsManagerStubContext.class, caller, true);
  }

  public static IStorageStatsManagerStubContext get(final Object caller) {
    return CloneReflection.create(IStorageStatsManagerStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IStorageStatsManagerStubContext.class);
  }
}
