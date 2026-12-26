package black.android.rms.resource;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Object;
import java.lang.reflect.Field;

@BClassNameNotProcess("android.rms.resource.ReceiverResource")
public interface ReceiverResourceLPContext {
  @BFieldSetNotProcess
  void _set_mResourceConfig(final Object value);

  @BFieldCheckNotProcess
  Field _check_mResourceConfig();

  @BFieldNotProcess
  Object mResourceConfig();
}
