package black.android.content.pm;

import android.content.pm.Signature;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BFieldCheckNotProcess;
import com.silospace.reflection.annotation.BFieldNotProcess;
import com.silospace.reflection.annotation.BFieldSetNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.Boolean;
import java.lang.Object;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.content.pm.PackageParser$SigningDetails")
public interface PackageParserSigningDetailsContext {
  @BMethodCheckNotProcess
  Method _check_hasPastSigningCertificates();

  Boolean hasPastSigningCertificates();

  @BMethodCheckNotProcess
  Method _check_hasSignatures();

  Boolean hasSignatures();

  @BFieldSetNotProcess
  void _set_pastSigningCertificates(final Object value);

  @BFieldCheckNotProcess
  Field _check_pastSigningCertificates();

  @BFieldNotProcess
  Signature[] pastSigningCertificates();

  @BFieldSetNotProcess
  void _set_signatures(final Object value);

  @BFieldCheckNotProcess
  Field _check_signatures();

  @BFieldNotProcess
  Signature[] signatures();
}
