package black.android.app.job;

import android.content.Intent;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.Integer;
import java.lang.Object;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.app.job.JobWorkItem")
public interface JobWorkItemContext {
  @BMethodCheckNotProcess
  Method _check_getIntent();

  Intent getIntent();

  @BFieldSetNotProcess
  void _set_mDeliveryCount(final Object value);

  @BFieldCheckNotProcess
  Field _check_mDeliveryCount();

  @BFieldNotProcess
  Integer mDeliveryCount();

  @BFieldSetNotProcess
  void _set_mGrants(final Object value);

  @BFieldCheckNotProcess
  Field _check_mGrants();

  @BFieldNotProcess
  Object mGrants();

  @BFieldSetNotProcess
  void _set_mWorkId(final Object value);

  @BFieldCheckNotProcess
  Field _check_mWorkId();

  @BFieldNotProcess
  Integer mWorkId();
}
