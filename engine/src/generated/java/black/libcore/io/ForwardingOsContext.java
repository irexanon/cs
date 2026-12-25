package black.libcore.io;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Object;
import java.lang.reflect.Field;

@BClassNameNotProcess("libcore.io.ForwardingOs")
public interface ForwardingOsContext {
  @BFieldSetNotProcess
  void _set_os(final Object value);

  @BFieldCheckNotProcess
  Field _check_os();

  @BFieldNotProcess
  Object os();
}
