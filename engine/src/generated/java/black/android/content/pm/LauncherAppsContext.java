package black.android.content.pm;

import android.content.pm.PackageManager;
import android.os.IInterface;
import android.os.UserManager;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Object;
import java.lang.reflect.Field;

@BClassNameNotProcess("android.content.pm.LauncherApps")
public interface LauncherAppsContext {
  @BFieldSetNotProcess
  void _set_mPm(final Object value);

  @BFieldCheckNotProcess
  Field _check_mPm();

  @BFieldNotProcess
  PackageManager mPm();

  @BFieldSetNotProcess
  void _set_mService(final Object value);

  @BFieldCheckNotProcess
  Field _check_mService();

  @BFieldNotProcess
  IInterface mService();

  @BFieldSetNotProcess
  void _set_mUserManager(final Object value);

  @BFieldCheckNotProcess
  Field _check_mUserManager();

  @BFieldNotProcess
  UserManager mUserManager();
}
