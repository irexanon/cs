package black.java.io;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Object;
import java.lang.reflect.Field;

@BClassNameNotProcess("java.io.File")
public interface FileStatic {
  @BFieldSetNotProcess
  void _set_fs(final Object value);

  @BFieldCheckNotProcess
  Field _check_fs();

  @BFieldNotProcess
  Object fs();
}
