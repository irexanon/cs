package black.android.content;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRSyncInfo {
  public static SyncInfoStatic getWithException() {
    return CloneReflection.create(SyncInfoStatic.class, null, true);
  }

  public static SyncInfoStatic get() {
    return CloneReflection.create(SyncInfoStatic.class, null, false);
  }

  public static SyncInfoContext getWithException(final Object caller) {
    return CloneReflection.create(SyncInfoContext.class, caller, true);
  }

  public static SyncInfoContext get(final Object caller) {
    return CloneReflection.create(SyncInfoContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(SyncInfoContext.class);
  }
}
