package black.android.os.health;

import android.os.IInterface;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Object;
import java.lang.reflect.Field;

@BClassNameNotProcess("android.os.health.SystemHealthManager")
public interface SystemHealthManagerContext {
  @BFieldSetNotProcess
  void _set_mBatteryStats(final Object value);

  @BFieldCheckNotProcess
  Field _check_mBatteryStats();

  @BFieldNotProcess
  IInterface mBatteryStats();
}
