package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRActivityThreadActivityClientRecord {
  public static ActivityThreadActivityClientRecordStatic getWithException() {
    return CloneReflection.create(ActivityThreadActivityClientRecordStatic.class, null, true);
  }

  public static ActivityThreadActivityClientRecordStatic get() {
    return CloneReflection.create(ActivityThreadActivityClientRecordStatic.class, null, false);
  }

  public static ActivityThreadActivityClientRecordContext getWithException(final Object caller) {
    return CloneReflection.create(ActivityThreadActivityClientRecordContext.class, caller, true);
  }

  public static ActivityThreadActivityClientRecordContext get(final Object caller) {
    return CloneReflection.create(ActivityThreadActivityClientRecordContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ActivityThreadActivityClientRecordContext.class);
  }
}
