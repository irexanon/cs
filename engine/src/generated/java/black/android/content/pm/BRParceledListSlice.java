package black.android.content.pm;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRParceledListSlice {
  public static ParceledListSliceStatic getWithException() {
    return CloneReflection.create(ParceledListSliceStatic.class, null, true);
  }

  public static ParceledListSliceStatic get() {
    return CloneReflection.create(ParceledListSliceStatic.class, null, false);
  }

  public static ParceledListSliceContext getWithException(final Object caller) {
    return CloneReflection.create(ParceledListSliceContext.class, caller, true);
  }

  public static ParceledListSliceContext get(final Object caller) {
    return CloneReflection.create(ParceledListSliceContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ParceledListSliceContext.class);
  }
}
