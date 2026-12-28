package black.android.app;

import android.os.IInterface;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Integer;
import java.lang.Object;
import java.lang.reflect.Field;

@BClassNameNotProcess("android.app.AlarmManager")
public interface AlarmManagerContext {
  @BFieldSetNotProcess
  void _set_mService(final Object value);

  @BFieldCheckNotProcess
  Field _check_mService();

  @BFieldNotProcess
  IInterface mService();

  @BFieldSetNotProcess
  void _set_mTargetSdkVersion(final Object value);

  @BFieldCheckNotProcess
  Field _check_mTargetSdkVersion();

  @BFieldNotProcess
  Integer mTargetSdkVersion();
}
