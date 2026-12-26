package black.android.app.servertransaction;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRTopResumedActivityChangeItem {
  public static TopResumedActivityChangeItemStatic getWithException() {
    return CloneReflection.create(TopResumedActivityChangeItemStatic.class, null, true);
  }

  public static TopResumedActivityChangeItemStatic get() {
    return CloneReflection.create(TopResumedActivityChangeItemStatic.class, null, false);
  }

  public static TopResumedActivityChangeItemContext getWithException(final Object caller) {
    return CloneReflection.create(TopResumedActivityChangeItemContext.class, caller, true);
  }

  public static TopResumedActivityChangeItemContext get(final Object caller) {
    return CloneReflection.create(TopResumedActivityChangeItemContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(TopResumedActivityChangeItemContext.class);
  }
}
