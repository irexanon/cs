package black.android.app.backup;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIBackupManager {
  public static IBackupManagerStatic getWithException() {
    return CloneReflection.create(IBackupManagerStatic.class, null, true);
  }

  public static IBackupManagerStatic get() {
    return CloneReflection.create(IBackupManagerStatic.class, null, false);
  }

  public static IBackupManagerContext getWithException(final Object caller) {
    return CloneReflection.create(IBackupManagerContext.class, caller, true);
  }

  public static IBackupManagerContext get(final Object caller) {
    return CloneReflection.create(IBackupManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IBackupManagerContext.class);
  }
}
