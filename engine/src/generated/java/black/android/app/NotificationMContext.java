package black.android.app;

import android.graphics.drawable.Icon;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Object;
import java.lang.reflect.Field;

@BClassNameNotProcess("android.app.Notification")
public interface NotificationMContext {
  @BFieldSetNotProcess
  void _set_mLargeIcon(final Object value);

  @BFieldCheckNotProcess
  Field _check_mLargeIcon();

  @BFieldNotProcess
  Icon mLargeIcon();

  @BFieldSetNotProcess
  void _set_mSmallIcon(final Object value);

  @BFieldCheckNotProcess
  Field _check_mSmallIcon();

  @BFieldNotProcess
  Icon mSmallIcon();
}
