package com.silospace.reflection;


import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Hashtable;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.Filer;
import javax.annotation.processing.Messager;
import javax.annotation.processing.ProcessingEnvironment;
import javax.annotation.processing.Processor;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.MirroredTypeException;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Elements;

import com.silospace.reflection.annotation.BClass;
import com.silospace.reflection.annotation.BConstructor;
import com.silospace.reflection.annotation.BField;
import com.silospace.reflection.annotation.BMethod;
import com.silospace.reflection.annotation.BStaticField;
import com.silospace.reflection.annotation.BStaticMethod;
import com.silospace.reflection.annotation.BClassName;
import com.silospace.reflection.proxy.CloneReflectionInterfaceProxy;
import com.silospace.reflection.proxy.CloneReflectionProxy;


// Registered manually in META-INF/services (AutoService generation proved unreliable in CI cache).
public class CloneReflectionProcessor extends AbstractProcessor {

    private Map<String, CloneReflectionProxy> mCloneReflectionProxies;
    private Map<String, CloneReflectionInterfaceProxy> mCloneReflectionInterfaceProxies;
    private Map<String, String> mRealMaps = new HashMap<>();

    private boolean mGenerated;
    private Messager mMessager;
    private Elements mElementUtils; 
    private Filer mFiler;

    @Override
    public synchronized void init(ProcessingEnvironment processingEnv) {
        super.init(processingEnv);
        mMessager = processingEnv.getMessager();
        mElementUtils = processingEnv.getElementUtils();
        mFiler = processingEnv.getFiler();
        mCloneReflectionProxies = new Hashtable<>();
        mCloneReflectionInterfaceProxies = new Hashtable<>();
        mRealMaps = new Hashtable<>();
    }

    @Override
    public Set<String> getSupportedAnnotationTypes() {
        HashSet<String> supportTypes = new LinkedHashSet<>();
        supportTypes.add(BClass.class.getCanonicalName());
        supportTypes.add(BClassName.class.getCanonicalName());

        supportTypes.add(BField.class.getCanonicalName());
        supportTypes.add(BStaticField.class.getCanonicalName());

        supportTypes.add(BMethod.class.getCanonicalName());
        supportTypes.add(BStaticMethod.class.getCanonicalName());

        supportTypes.add(BConstructor.class.getCanonicalName());
        return supportTypes;
    }

    @Override
    public SourceVersion getSupportedSourceVersion() {
        return SourceVersion.latestSupported();
    }

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
        // Generate exactly once, in the first round that carries the stub
        // annotations. Later rounds (generated sources) previously
        // re-ran generation, hit FilerException, swallowed it via
        // printStackTrace, and could leave BR* classes missing.
        if (mGenerated || roundEnv.processingOver()) {
            return true;
        }
        mCloneReflectionProxies.clear();
        mCloneReflectionInterfaceProxies.clear();
        mRealMaps.clear();

        for (Element element : roundEnv.getElementsAnnotatedWith(BClassName.class)) {
            BClassName annotation = element.getAnnotation(BClassName.class);
            doProcess(element, annotation.value());
        }

        for (Element element : roundEnv.getElementsAnnotatedWith(BClass.class)) {
            BClass annotation = element.getAnnotation(BClass.class);
            String aClass = getClass(annotation).toString();
            doProcess(element, aClass);
        }

        for (Element element : roundEnv.getElementsAnnotatedWith(BStaticMethod.class)) {
            doInterfaceProcess(element, true, false);
        }
        for (Element element : roundEnv.getElementsAnnotatedWith(BMethod.class)) {
            doInterfaceProcess(element, false, false);
        }
        for (Element element : roundEnv.getElementsAnnotatedWith(BStaticField.class)) {
            doInterfaceProcess(element, true, true);
        }
        for (Element element : roundEnv.getElementsAnnotatedWith(BField.class)) {
            doInterfaceProcess(element, false, true);
        }
        for (Element element : roundEnv.getElementsAnnotatedWith(BConstructor.class)) {
            doInterfaceProcess(element, true, false);
        }

        if (mCloneReflectionProxies.isEmpty()
                && mCloneReflectionInterfaceProxies.isEmpty()) {
            // No stub annotations in this round; wait for a later one
            // instead of marking generation done with zero output.
            return true;
        }
        mGenerated = true;
        for (CloneReflectionInterfaceProxy value : mCloneReflectionInterfaceProxies.values()) {
            try {
                value.setRealMap(mRealMaps);
                value.generateInterfaceCode().writeTo(mFiler);
            } catch (IOException e) {
                mMessager.printMessage(javax.tools.Diagnostic.Kind.ERROR,
                        "CloneReflectionProcessor failed to generate interface: " + e);
            }
        }
        for (CloneReflectionProxy value : mCloneReflectionProxies.values()) {
            try {
                value.generateJavaCode().writeTo(mFiler);
            } catch (IOException e) {
                mMessager.printMessage(javax.tools.Diagnostic.Kind.ERROR,
                        "CloneReflectionProcessor failed to generate: " + e);
            }
        }
        return true;
    }

    private void doInterfaceProcess(Element element, boolean isStatic, boolean isField) {
        String className = element.getEnclosingElement().asType().toString();
        ExecutableElement executableElement = (ExecutableElement) element;
        String packageName = mElementUtils.getPackageOf(executableElement).getQualifiedName().toString();

        CloneReflectionInterfaceInfo interfaceInfo = new CloneReflectionInterfaceInfo();
        interfaceInfo.setExecutableElement(executableElement);
        interfaceInfo.setField(isField);

        CloneReflectionInterfaceProxy reflectionInterfaceProxy = getReflectionInterfaceProxy(packageName,
                className + (isStatic ? "Static" : "Context"),
                className);
        reflectionInterfaceProxy.add(interfaceInfo);
    }

    private void doProcess(Element element, String realClassName) {
        String packageName = mElementUtils.getPackageOf(element).getQualifiedName().toString();
        String className = element.asType().toString();
        CloneReflectionInfo info = new CloneReflectionInfo();
        info.setRealClass(realClassName);
        info.setClassName(className);

        getReflectionProxy(packageName, className, info);

        
        getReflectionInterfaceProxy(packageName, className + "Context",
                className);
        getReflectionInterfaceProxy(packageName, className + "Static",
                className);
        mRealMaps.put(className, realClassName);
    }

    private static TypeMirror getClass(BClass annotation) {
        try {
            annotation.value(); 
        } catch (MirroredTypeException mte) {
            return mte.getTypeMirror();
        }
        return null; 
    }

    public CloneReflectionProxy getReflectionProxy(String packageName, String className, CloneReflectionInfo info) {
        CloneReflectionProxy cloneReflectionProxy = mCloneReflectionProxies.get(className);
        if (cloneReflectionProxy == null) {
            cloneReflectionProxy = new CloneReflectionProxy(packageName, info);
            mCloneReflectionProxies.put(className, cloneReflectionProxy);
        }
        return cloneReflectionProxy;
    }

    public CloneReflectionInterfaceProxy getReflectionInterfaceProxy(String packageName, String className, String origClassName) {
        CloneReflectionInterfaceProxy cloneReflectionProxy = mCloneReflectionInterfaceProxies.get(className);
        if (cloneReflectionProxy == null) {
            cloneReflectionProxy = new CloneReflectionInterfaceProxy(packageName, className, origClassName);
            mCloneReflectionInterfaceProxies.put(className, cloneReflectionProxy);
        }
        return cloneReflectionProxy;
    }
}
