package black.com.android.internal;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import java.lang.Integer;
import java.lang.Object;
import java.lang.reflect.Field;

@BClassNameNotProcess("com.android.internal.R$layout")
public interface RlayoutStatic {
  @BFieldSetNotProcess
  void _set_resolver_list(final Object value);

  @BFieldCheckNotProcess
  Field _check_resolver_list();

  @BFieldNotProcess
  Integer resolver_list();
}
