package black.android.content;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.Object;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.content.AttributionSource")
public interface AttributionSourceContext {
  @BMethodCheckNotProcess
  Method _check_getNext();

  Object getNext();

  @BFieldSetNotProcess
  void _set_mAttributionSourceState(final Object value);

  @BFieldCheckNotProcess
  Field _check_mAttributionSourceState();

  @BFieldNotProcess
  Object mAttributionSourceState();
}
