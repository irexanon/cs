package black.android.app.usage;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRStorageStats {
  public static StorageStatsStatic getWithException() {
    return CloneReflection.create(StorageStatsStatic.class, null, true);
  }

  public static StorageStatsStatic get() {
    return CloneReflection.create(StorageStatsStatic.class, null, false);
  }

  public static StorageStatsContext getWithException(final Object caller) {
    return CloneReflection.create(StorageStatsContext.class, caller, true);
  }

  public static StorageStatsContext get(final Object caller) {
    return CloneReflection.create(StorageStatsContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(StorageStatsContext.class);
  }
}
