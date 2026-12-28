package black.android.app.servertransaction;

import android.content.Intent;
import android.content.pm.ActivityInfo;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Object;
import java.lang.reflect.Field;

@BClassNameNotProcess("android.app.servertransaction.LaunchActivityItem")
public interface LaunchActivityItemContext {
  @BFieldSetNotProcess
  void _set_mInfo(final Object value);

  @BFieldCheckNotProcess
  Field _check_mInfo();

  @BFieldNotProcess
  ActivityInfo mInfo();

  @BFieldSetNotProcess
  void _set_mIntent(final Object value);

  @BFieldCheckNotProcess
  Field _check_mIntent();

  @BFieldNotProcess
  Intent mIntent();
}
