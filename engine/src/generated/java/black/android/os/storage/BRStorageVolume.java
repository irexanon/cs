package black.android.os.storage;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRStorageVolume {
  public static StorageVolumeStatic getWithException() {
    return CloneReflection.create(StorageVolumeStatic.class, null, true);
  }

  public static StorageVolumeStatic get() {
    return CloneReflection.create(StorageVolumeStatic.class, null, false);
  }

  public static StorageVolumeContext getWithException(final Object caller) {
    return CloneReflection.create(StorageVolumeContext.class, caller, true);
  }

  public static StorageVolumeContext get(final Object caller) {
    return CloneReflection.create(StorageVolumeContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(StorageVolumeContext.class);
  }
}
