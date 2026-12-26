package black.android.telephony;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRCellSignalStrengthCdma {
  public static CellSignalStrengthCdmaStatic getWithException() {
    return CloneReflection.create(CellSignalStrengthCdmaStatic.class, null, true);
  }

  public static CellSignalStrengthCdmaStatic get() {
    return CloneReflection.create(CellSignalStrengthCdmaStatic.class, null, false);
  }

  public static CellSignalStrengthCdmaContext getWithException(final Object caller) {
    return CloneReflection.create(CellSignalStrengthCdmaContext.class, caller, true);
  }

  public static CellSignalStrengthCdmaContext get(final Object caller) {
    return CloneReflection.create(CellSignalStrengthCdmaContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(CellSignalStrengthCdmaContext.class);
  }
}
