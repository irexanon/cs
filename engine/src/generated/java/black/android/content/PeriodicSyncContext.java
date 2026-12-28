package black.android.content;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Long;
import java.lang.Object;
import java.lang.reflect.Field;

@BClassNameNotProcess("android.content.PeriodicSync")
public interface PeriodicSyncContext {
  @BFieldSetNotProcess
  void _set_flexTime(final Object value);

  @BFieldCheckNotProcess
  Field _check_flexTime();

  @BFieldNotProcess
  Long flexTime();
}
