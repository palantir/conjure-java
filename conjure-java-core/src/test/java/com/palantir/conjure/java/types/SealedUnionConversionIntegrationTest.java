/*
 * (c) Copyright 2026 Palantir Technologies Inc. All rights reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.palantir.conjure.java.types;

import static com.google.testing.compile.CompilationSubject.assertThat;

import com.fasterxml.jackson.annotation.JsonTypeName;
import com.google.testing.compile.Compilation;
import com.google.testing.compile.Compiler;
import com.google.testing.compile.JavaFileObjects;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.JavaFile;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.TypeName;
import com.palantir.javapoet.TypeSpec;
import com.palantir.logsafe.exceptions.SafeUncheckedIoException;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.util.ElementFilter;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

final class SealedUnionConversionIntegrationTest {
    @ParameterizedTest
    @ValueSource(ints = {17, 21, 25})
    void compilesConverterForEveryKnownVariant(int release) {
        Compilation compilation = Compiler.javac()
                .withOptions("--release", release)
                .withProcessors(new ConversionProcessor())
                .compile(JavaFileObjects.forSourceString("example.Conversion", """
                    package example;

                    import sealedunions.com.palantir.product.SimpleUnion;

                    @FunctionalInterface
                    interface Conversion {
                        dialogue.com.palantir.product.SimpleUnion convert(SimpleUnion source);
                    }
                    """));
        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("example.GeneratedConversion");
    }

    /** Exercises the variant discovery used by downstream annotation processors on compiled Conjure classes. */
    @SupportedAnnotationTypes("java.lang.FunctionalInterface")
    private static final class ConversionProcessor extends AbstractProcessor {
        @Override
        public SourceVersion getSupportedSourceVersion() {
            return SourceVersion.latestSupported();
        }

        @Override
        public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment round) {
            for (TypeElement conversion :
                    ElementFilter.typesIn(round.getElementsAnnotatedWith(FunctionalInterface.class))) {
                ExecutableElement method = ElementFilter.methodsIn(conversion.getEnclosedElements())
                        .get(0);
                TypeElement source = (TypeElement) processingEnv
                        .getTypeUtils()
                        .asElement(method.getParameters().get(0).asType());
                Map<String, TypeElement> variants = new TreeMap<>();
                for (TypeElement type : ElementFilter.typesIn(source.getEnclosedElements())) {
                    JsonTypeName name = type.getAnnotation(JsonTypeName.class);
                    if (name != null) {
                        variants.put(name.value(), type);
                    }
                }

                TypeName target = TypeName.get(method.getReturnType());
                MethodSpec.Builder convert = MethodSpec.overriding(method);
                if (processingEnv.getSourceVersion().compareTo(SourceVersion.valueOf("RELEASE_21")) >= 0) {
                    convert.beginControlFlow("return switch (source)");
                    variants.forEach((name, type) -> convert.addStatement(
                            "case $T value -> $T.$L(value.value())", ClassName.get(type), target, name));
                    convert.addStatement(
                            "case $T.Unknown value -> $T.unknown(value.type(), value.value().get(value.type()))",
                            ClassName.get(source),
                            target);
                    convert.endControlFlow("");
                } else {
                    convert.addCode("return source.accept($T.Visitor.<$T>builder()", ClassName.get(source), target);
                    variants.keySet().forEach(name -> convert.addCode(".$L($T::$L)", name, target, name));
                    convert.addStatement(".throwOnUnknown().build())");
                }

                TypeSpec generated = TypeSpec.classBuilder("GeneratedConversion")
                        .addSuperinterface(ClassName.get(conversion))
                        .addMethod(convert.build())
                        .build();
                try {
                    JavaFile.builder("example", generated).build().writeTo(processingEnv.getFiler());
                } catch (IOException e) {
                    throw new SafeUncheckedIoException(e);
                }
            }
            return false;
        }
    }
}
