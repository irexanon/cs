package black.android.telephony;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRNeighboringCellInfo {
  public static NeighboringCellInfoStatic getWithException() {
    return CloneReflection.create(NeighboringCellInfoStatic.class, null, true);
  }

  public static NeighboringCellInfoStatic get() {
    return CloneReflection.create(NeighboringCellInfoStatic.class, null, false);
  }

  public static NeighboringCellInfoContext getWithException(final Object caller) {
    return CloneReflection.create(NeighboringCellInfoContext.class, caller, true);
  }

  public static NeighboringCellInfoContext get(final Object caller) {
    return CloneReflection.create(NeighboringCellInfoContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(NeighboringCellInfoContext.class);
  }
}
