/*
 * (c) Copyright 2018 Palantir Technologies Inc. All rights reserved.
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

import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.fasterxml.jackson.annotation.JsonValue;
import com.fasterxml.jackson.annotation.Nulls;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Iterators;
import com.google.common.collect.PeekingIterator;
import com.palantir.conjure.java.ConjureAnnotations;
import com.palantir.conjure.java.Options;
import com.palantir.conjure.java.lib.internal.ConjureCollections;
import com.palantir.conjure.java.lib.internal.ConjureJacksonSupport;
import com.palantir.conjure.java.util.JavaNameSanitizer;
import com.palantir.conjure.java.util.Javadoc;
import com.palantir.conjure.java.util.Packages;
import com.palantir.conjure.java.util.Primitives;
import com.palantir.conjure.java.util.StableCollectors;
import com.palantir.conjure.java.util.TypeFunctions;
import com.palantir.conjure.java.visitor.DefaultableTypeVisitor;
import com.palantir.conjure.spec.FieldDefinition;
import com.palantir.conjure.spec.FieldName;
import com.palantir.conjure.spec.LogSafety;
import com.palantir.conjure.spec.Type;
import com.palantir.conjure.spec.TypeDefinition;
import com.palantir.conjure.spec.UnionDefinition;
import com.palantir.conjure.visitor.TypeVisitor;
import com.palantir.javapoet.AnnotationSpec;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.FieldSpec;
import com.palantir.javapoet.JavaFile;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.NameAllocator;
import com.palantir.javapoet.ParameterSpec;
import com.palantir.javapoet.ParameterizedTypeName;
import com.palantir.javapoet.TypeName;
import com.palantir.javapoet.TypeSpec;
import com.palantir.javapoet.TypeVariableName;
import com.palantir.logsafe.DoNotLog;
import com.palantir.logsafe.Safe;
import com.palantir.logsafe.SafeArg;
import com.palantir.logsafe.exceptions.SafeIllegalArgumentException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.DoubleFunction;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.annotation.Nonnull;
import javax.lang.model.element.Modifier;
import org.apache.commons.lang3.StringUtils;

public final class UnionGenerator {

    private static final String VALUE_FIELD_NAME = "value";
    public static final String UNKNOWN_TYPE_PARAM_NAME = "unknownType";
    public static final String UNKNOWN_VALUE_PARAM_NAME = "unknownValue";
    private static final String UNKNOWN_WRAPPER_CLASS_NAME = "UnknownWrapper";
    private static final String VISIT_UNKNOWN_METHOD_NAME = "visitUnknown";
    private static final String COMPLETED = "completed_";
    private static final TypeVariableName TYPE_VARIABLE = TypeVariableName.get("T");
    private static final int MAX_VALUES_FOR_BUILDER = 100;

    // If the member type is not known, a String containing the name of the unknown type is used.
    private static final TypeName UNKNOWN_MEMBER_TYPE = ClassName.get(String.class);
    private static final TypeName UNKNOWN_VALUE_TYPE = ClassName.get(Object.class);

    private static final String SEALED_KNOWN_INTERFACE = "Known";
    private static final Set<String> INHERITED_DESERIALIZER_TYPE_NAMES =
            inheritedMemberTypeNames(ConjureJacksonSupport.UnionDeserializer.class);

    private static final String SEALED_UNKNOWN_VARIANT_NAME = "Unknown";
    private static final String DESERIALIZER_CLASS_NAME = "Deserializer";

    public static JavaFile generateUnionType(
            TypeMapper typeMapper,
            SafetyEvaluator safetyEvaluator,
            Map<com.palantir.conjure.spec.TypeName, TypeDefinition> typesMap,
            UnionDefinition typeDef,
            Options options) {
        com.palantir.conjure.spec.TypeName prefixedTypeName =
                Packages.getPrefixedName(typeDef.getTypeName(), options.packagePrefix());
        ClassName unionClass = ClassName.get(prefixedTypeName.getPackage(), prefixedTypeName.getName());
        ClassName visitorClass = unionClass.nestedClass("Visitor");
        Optional<ClassName> maybeVisitorBuilderClass = typeDef.getUnion().size() <= MAX_VALUES_FOR_BUILDER
                ? Optional.of(unionClass.nestedClass("VisitorBuilder"))
                : Optional.empty();

        Map<FieldDefinition, TypeName> memberTypes = typeDef.getUnion().stream()
                .collect(StableCollectors.toLinkedMap(
                        Function.identity(),
                        entry -> ConjureAnnotations.withSafety(
                                typeMapper.getClassName(entry.getType()), safetyEvaluator.getUsageTimeSafety(entry))));

        if (options.sealedUnions()) {
            NameAllocator helperNames = new NameAllocator();
            helperNames.newName(unionClass.simpleName());
            helperNames.newName("Base");
            helperNames.newName("Visitor");
            helperNames.newName("VisitorBuilder");
            helperNames.newName(UNKNOWN_WRAPPER_CLASS_NAME);
            helperNames.newName(SEALED_KNOWN_INTERFACE);
            helperNames.newName(SEALED_UNKNOWN_VARIANT_NAME);
            for (FieldDefinition member : typeDef.getUnion()) {
                helperNames.newName(
                        sealedVariantClass(unionClass, member.getFieldName()).simpleName());
            }
            ClassName deserializerClass = unionClass.nestedClass(helperNames.newName(DESERIALIZER_CLASS_NAME));

            ClassName unknownVariant = unionClass.nestedClass(SEALED_UNKNOWN_VARIANT_NAME);
            List<AnnotationSpec> safety =
                    ConjureAnnotations.safety(safetyEvaluator.evaluate(TypeDefinition.union(typeDef)));

            TypeSpec.Builder typeBuilder = TypeSpec.classBuilder(
                            typeDef.getTypeName().getName())
                    .addAnnotations(safety)
                    .addAnnotation(ConjureAnnotations.getConjureGeneratedAnnotation(UnionGenerator.class))
                    .addAnnotation(generateJsonDeserialize(deserializerClass))
                    .addAnnotation(generateJsonSerialize())
                    .addAnnotation(ignoreUnknownAnnotation())
                    .addModifiers(Modifier.PUBLIC, Modifier.ABSTRACT, Modifier.SEALED)
                    .addPermittedSubclasses(typeDef.getUnion().stream()
                            .map(memberTypeDef -> sealedVariantClass(unionClass, memberTypeDef.getFieldName()))
                            .toList())
                    .addPermittedSubclass(unknownVariant)
                    .addTypes(generateSealedKnownInterface(unionClass, typeDef.getUnion()))
                    .addMethods(generateStaticFactories(
                            typeMapper, unionClass, typeDef.getUnion(), safetyEvaluator, options))
                    .addMethods(generateSealedThrowOnUnknown(unionClass, unknownVariant, typeDef.getUnion()))
                    .addTypes(generateWrapperClasses(
                            typeMapper,
                            safetyEvaluator,
                            typesMap,
                            unionClass,
                            visitorClass,
                            typeDef.getUnion(),
                            options))
                    .addType(generateUnknownWrapper(unionClass, visitorClass, options))
                    .addType(generateDeserializer(unionClass, deserializerClass, typeDef.getUnion()));

            if (DoNotLogToStringRendering.from(options).enabled()) {
                typeBuilder.addMethod(
                        dangerousToString().addStatement("return toString()").build());
            }

            typeDef.getDocs().ifPresent(docs -> typeBuilder.addJavadoc("$L", Javadoc.render(docs)));

            if (options.sealedUnionVisitors()) {
                typeBuilder
                        .addMethod(generateAcceptVisitorMethodSignature(visitorClass))
                        .addType(generateVisitor(
                                unionClass, visitorClass, memberTypes, maybeVisitorBuilderClass, options));

                maybeVisitorBuilderClass.ifPresent(visitorBuilderClass -> typeBuilder
                        .addType(generateVisitorBuilder(
                                unionClass, visitorClass, visitorBuilderClass, memberTypes, options))
                        .addTypes(
                                generateVisitorBuilderStageInterfaces(unionClass, visitorClass, memberTypes, options)));
            }

            return JavaFile.builder(prefixedTypeName.getPackage(), typeBuilder.build())
                    .skipJavaLangImports(true)
                    .indent("    ")
                    .build();
        }

        ClassName baseClass = unionClass.nestedClass("Base");

        List<FieldSpec> fields =
                ImmutableList.of(FieldSpec.builder(baseClass, VALUE_FIELD_NAME, Modifier.PRIVATE, Modifier.FINAL)
                        .build());
        List<AnnotationSpec> safety =
                ConjureAnnotations.safety(safetyEvaluator.evaluate(TypeDefinition.union(typeDef)));

        TypeSpec.Builder typeBuilder = TypeSpec.classBuilder(
                        typeDef.getTypeName().getName())
                .addAnnotations(safety)
                .addAnnotation(ConjureAnnotations.getConjureGeneratedAnnotation(UnionGenerator.class))
                .addModifiers(Modifier.PUBLIC, Modifier.FINAL)
                .addFields(fields)
                .addMethod(generateConstructor(baseClass))
                .addMethod(generateGetValue(baseClass))
                .addMethods(
                        generateStaticFactories(typeMapper, unionClass, typeDef.getUnion(), safetyEvaluator, options))
                .addMethod(generateAcceptVisitMethod(visitorClass))
                .addType(generateVisitor(unionClass, visitorClass, memberTypes, maybeVisitorBuilderClass, options));

        maybeVisitorBuilderClass.ifPresent(visitorBuilderClass -> typeBuilder
                .addType(generateVisitorBuilder(unionClass, visitorClass, visitorBuilderClass, memberTypes, options))
                .addTypes(generateVisitorBuilderStageInterfaces(unionClass, visitorClass, memberTypes, options)));

        typeBuilder
                .addType(generateBase(baseClass, visitorClass, memberTypes, options))
                .addTypes(generateWrapperClasses(
                        typeMapper, safetyEvaluator, typesMap, baseClass, visitorClass, typeDef.getUnion(), options))
                .addType(generateUnknownWrapper(baseClass, visitorClass, options))
                .addMethod(MethodSpecs.createEquals(unionClass))
                .addMethod(MethodSpecs.createEqualTo(unionClass, fields))
                .addMethod(MethodSpecs.createHashCode(fields))
                .addMethod(MethodSpecs.createToString(
                                unionClass.simpleName(),
                                fields.stream()
                                        .map(fieldSpec -> FieldName.of(fieldSpec.name()))
                                        .collect(Collectors.toList()))
                        .toBuilder()
                        .addAnnotations(safety)
                        .build());

        if (DoNotLogToStringRendering.from(options).enabled()) {
            typeBuilder.addMethod(dangerousToString()
                    .addStatement(
                            "return $S + $N.dangerousToString() + '}'",
                            unionClass.simpleName() + "{value: ",
                            VALUE_FIELD_NAME)
                    .build());
        }

        typeDef.getDocs().ifPresent(docs -> typeBuilder.addJavadoc("$L", Javadoc.render(docs)));

        return JavaFile.builder(prefixedTypeName.getPackage(), typeBuilder.build())
                .skipJavaLangImports(true)
                .indent("    ")
                .build();
    }

    private static MethodSpec.Builder dangerousToString() {
        return MethodSpec.methodBuilder("dangerousToString")
                .addAnnotation(DoNotLog.class)
                .addModifiers(Modifier.PUBLIC)
                .returns(String.class);
    }

    /** Creates a backward compatible toString method. While in general, Conjure-Java does not provide any guarantees on
     * the toString representation of generated objects, the toString method is currently used when serializing error
     * parameters when JSON is not explicitly used. This is clunky because the sealedUnions implementation does not
     * generate any classes suffixed with `Wrapper`, yet such classes show up in the `toString` implementation. In a
     * future Conjure-Java change, we can update the toString method here to better represent the variant in the
     * sealedUnions implementation.
     */
    private static MethodSpec createLegacyToStringForSealedUnions(
            ClassName baseClassName,
            ClassName wrapperClassName,
            ClassName variantClass,
            DoNotLogToStringRendering rendering) {
        String prefix = baseClassName.simpleName() + '{' + VALUE_FIELD_NAME + ": " + wrapperClassName.simpleName() + '{'
                + VALUE_FIELD_NAME + ": ";
        return MethodSpec.methodBuilder("toString")
                .addAnnotation(Override.class)
                .addModifiers(Modifier.PUBLIC)
                .returns(ClassName.get(String.class))
                .addCode(CodeBlock.builder()
                        .add("return $S\n", prefix)
                        .add(" + $L", rendering.render(variantClass, CodeBlock.of("$N", VALUE_FIELD_NAME)))
                        .add(" + \"}}\";")
                        .build())
                .build();
    }

    private static AnnotationSpec generateJsonDeserialize(ClassName deserializerClass) {
        return AnnotationSpec.builder(JsonDeserialize.class)
                .addMember("using", "$T.class", deserializerClass)
                .build();
    }

    private static AnnotationSpec generateJsonSerialize() {
        return AnnotationSpec.builder(JsonSerialize.class)
                .addMember("using", "$T.class", ConjureJacksonSupport.UnionSerializer.class)
                .build();
    }

    private static AnnotationSpec ignoreUnknownAnnotation() {
        return AnnotationSpec.builder(JsonIgnoreProperties.class)
                .addMember("ignoreUnknown", "$L", true)
                .build();
    }

    private static List<TypeSpec> generateSealedKnownInterface(
            ClassName unionClass, List<FieldDefinition> memberTypeDefs) {
        if (memberTypeDefs.isEmpty()) {
            return List.of();
        }

        return List.of(TypeSpec.interfaceBuilder(SEALED_KNOWN_INTERFACE)
                .addModifiers(Modifier.PUBLIC, Modifier.SEALED)
                .addPermittedSubclasses(memberTypeDefs.stream()
                        .map(FieldDefinition::getFieldName)
                        .map(fieldName -> sealedVariantClass(unionClass, fieldName))
                        .toList())
                .build());
    }

    private static List<MethodSpec> generateSealedThrowOnUnknown(
            ClassName unionClass, ClassName unknownVariantClass, List<FieldDefinition> memberTypeDefs) {
        if (memberTypeDefs.isEmpty()) {
            return List.of();
        }

        ClassName knownInterface = unionClass.nestedClass(SEALED_KNOWN_INTERFACE);
        return List.of(MethodSpec.methodBuilder("throwOnUnknown")
                .addModifiers(Modifier.PUBLIC)
                .returns(knownInterface)
                .beginControlFlow("if (this instanceof $T)", unknownVariantClass)
                .addStatement(
                        "throw new $T($S, $T.of($S, (($T) this).type()))",
                        SafeIllegalArgumentException.class,
                        "Unknown variant of the '" + unionClass.simpleName() + "' union",
                        SafeArg.class,
                        "unknownType",
                        unknownVariantClass)
                .nextControlFlow("else")
                .addStatement("return ($T) this", knownInterface)
                .endControlFlow()
                .build());
    }

    private static MethodSpec generateConstructor(ClassName baseClass) {
        return MethodSpec.constructorBuilder()
                .addModifiers(Modifier.PRIVATE)
                .addAnnotation(ConjureAnnotations.delegatingJsonCreator())
                .addParameter(baseClass, VALUE_FIELD_NAME)
                // no null check because this constructor is private and is only called by nice factory methods
                .addStatement("this.$1L = $1L", VALUE_FIELD_NAME)
                .build();
    }

    private static MethodSpec generateGetValue(ClassName baseClass) {
        return MethodSpec.methodBuilder("getValue")
                .addModifiers(Modifier.PRIVATE)
                .addAnnotation(AnnotationSpec.builder(JsonValue.class).build())
                .addStatement("return $L", VALUE_FIELD_NAME)
                .returns(baseClass)
                .build();
    }

    private static List<MethodSpec> generateStaticFactories(
            TypeMapper typeMapper,
            ClassName unionClass,
            List<FieldDefinition> memberTypeDefs,
            SafetyEvaluator safetyEvaluator,
            Options options) {
        List<MethodSpec> staticFactories = memberTypeDefs.stream()
                .map(memberTypeDef -> {
                    FieldName memberName = sanitizeUnknown(memberTypeDef.getFieldName());
                    TypeName memberType = ConjureAnnotations.withSafety(
                            typeMapper.getClassName(memberTypeDef.getType()),
                            safetyEvaluator.getUsageTimeSafety(memberTypeDef));
                    String variableName = variableName();
                    // memberName is guarded to be a valid Java identifier and not to end in an underscore, so this is
                    // safe
                    MethodSpec.Builder builder = MethodSpec.methodBuilder(JavaNameSanitizer.sanitize(memberName))
                            .addModifiers(Modifier.PUBLIC, Modifier.STATIC)
                            .addParameter(ParameterSpec.builder(memberType, variableName)
                                    .build())
                            .returns(unionClass);
                    CodeBlock value = CodeBlock.of("$L", variableName);
                    if (hasOwnedCollection(memberTypeDef.getType(), options)) {
                        builder.addStatement(
                                "$L",
                                Expressions.requireNonNull(
                                        variableName, String.format("%s cannot be null", memberName.get())));
                        value = memberTypeDef.getType().accept(TypeVisitor.IS_MAP)
                                ? CodeBlock.of("new $T<>($L)", LinkedHashMap.class, variableName)
                                : CodeBlock.of(
                                        "$T.$L($L)",
                                        ConjureCollections.class,
                                        CollectionType.from(memberTypeDef.getType(), options)
                                                .getConjureCollectionStaticFactoryMethod(),
                                        variableName);
                    }
                    builder.addStatement(
                            options.sealedUnions()
                                    ? CodeBlock.of(
                                            "return new $T($L)", sealedVariantClass(unionClass, memberName), value)
                                    : CodeBlock.of(
                                            "return new $T(new $T($L))",
                                            unionClass,
                                            wrapperClass(unionClass, memberName),
                                            value));
                    Javadoc.render(memberTypeDef.getDocs(), memberTypeDef.getDeprecated())
                            .ifPresent(javadoc -> builder.addJavadoc("$L", javadoc));
                    memberTypeDef.getDeprecated().ifPresent(_deprecated -> builder.addAnnotation(Deprecated.class));
                    return builder.build();
                })
                .collect(Collectors.toList());
        staticFactories.add(generateUnknownStaticFactory(unionClass, memberTypeDefs, options));
        return staticFactories;
    }

    private static MethodSpec generateUnknownStaticFactory(
            ClassName unionClass, List<FieldDefinition> memberTypeDefs, Options options) {
        String typeParam = "type";
        String valueParam = "value";
        MethodSpec.Builder builder = MethodSpec.methodBuilder("unknown")
                .addModifiers(Modifier.PUBLIC, Modifier.STATIC)
                .addParameter(ParameterSpec.builder(String.class, typeParam)
                        .addAnnotation(Safe.class)
                        .build())
                .addParameter(ParameterSpec.builder(Object.class, valueParam)
                        .addAnnotations(ConjureAnnotations.safety(SafetyEvaluator.UNKNOWN_UNION_VARINT_SAFETY))
                        .build())
                .returns(unionClass);
        // begin switch statement
        builder.beginControlFlow("switch($L)", Expressions.requireNonNull(typeParam, "Type is required"));
        // add all cases
        memberTypeDefs.forEach(memberTypeDef -> {
            String memberName = memberTypeDef.getFieldName().get();
            builder.addCode("case $S:", memberName);
            builder.addStatement(
                    "throw new $T($S)",
                    SafeIllegalArgumentException.class,
                    "Unknown type cannot be created as the provided type is known: " + memberName);
        });
        // add default case, which actually builds the unknown
        builder.addCode("default:");
        CodeBlock singletonMap = CodeBlock.of("$T.singletonMap($N, $N)", Collections.class, typeParam, valueParam);
        builder.addStatement(
                options.sealedUnions()
                        ? CodeBlock.of(
                                "return new $T($N, $L)",
                                unionClass.nestedClass(SEALED_UNKNOWN_VARIANT_NAME),
                                typeParam,
                                singletonMap)
                        : CodeBlock.of(
                                "return new $T(new $T($N, $L))",
                                unionClass,
                                wrapperClass(unionClass, FieldName.of("unknown")),
                                typeParam,
                                singletonMap));
        builder.endControlFlow();
        return builder.build();
    }

    private static MethodSpec generateAcceptVisitMethod(ClassName visitorClass) {
        ParameterizedTypeName parameterizedVisitorClass = ParameterizedTypeName.get(visitorClass, TYPE_VARIABLE);
        ParameterSpec visitor =
                ParameterSpec.builder(parameterizedVisitorClass, "visitor").build();
        return MethodSpec.methodBuilder("accept")
                .addModifiers(Modifier.PUBLIC)
                .addParameter(visitor)
                .addTypeVariable(TYPE_VARIABLE)
                .addStatement("return $L.accept($N)", VALUE_FIELD_NAME, visitor)
                .returns(TYPE_VARIABLE)
                .build();
    }

    private static MethodSpec generateAcceptVisitorMethodSignature(ClassName visitorClass) {
        ParameterizedTypeName parameterizedVisitorClass = ParameterizedTypeName.get(visitorClass, TYPE_VARIABLE);
        ParameterSpec visitor =
                ParameterSpec.builder(parameterizedVisitorClass, "visitor").build();
        return MethodSpec.methodBuilder("accept")
                .addParameter(visitor)
                .addModifiers(Modifier.PUBLIC, Modifier.ABSTRACT)
                .addTypeVariable(TYPE_VARIABLE)
                .returns(TYPE_VARIABLE)
                .build();
    }

    private static TypeSpec generateVisitor(
            ClassName unionClass,
            ClassName visitorClass,
            Map<FieldDefinition, TypeName> memberTypes,
            Optional<ClassName> maybeVisitorBuilderClass,
            Options options) {
        TypeSpec.Builder visitorBuilder = TypeSpec.interfaceBuilder(visitorClass)
                .addModifiers(Modifier.PUBLIC, Modifier.STATIC)
                .addTypeVariable(TYPE_VARIABLE)
                .addMethods(generateMemberVisitMethods(memberTypes));
        MethodSpec.Builder visitUnknownBuilder = MethodSpec.methodBuilder(VISIT_UNKNOWN_METHOD_NAME)
                .addModifiers(Modifier.PUBLIC, Modifier.ABSTRACT)
                .addParameter(ParameterSpec.builder(UNKNOWN_MEMBER_TYPE, UNKNOWN_TYPE_PARAM_NAME)
                        .addAnnotation(Safe.class)
                        .build())
                .returns(TYPE_VARIABLE);
        if (options.unionsWithUnknownValues()) {
            visitUnknownBuilder.addParameter(ParameterSpec.builder(UNKNOWN_VALUE_TYPE, UNKNOWN_VALUE_PARAM_NAME)
                    .addAnnotations(ConjureAnnotations.safety(SafetyEvaluator.UNKNOWN_UNION_VARINT_SAFETY))
                    .build());
        }
        visitorBuilder.addMethod(visitUnknownBuilder.build());
        maybeVisitorBuilderClass.ifPresent(visitorBuilderClass -> visitorBuilder
                .addMethod(MethodSpec.methodBuilder("builder")
                        .addModifiers(Modifier.PUBLIC, Modifier.STATIC)
                        .addTypeVariable(TYPE_VARIABLE)
                        .addStatement("return new $T<$T>()", visitorBuilderClass, TYPE_VARIABLE)
                        .returns(ParameterizedTypeName.get(
                                visitorStageInterfaceName(
                                        unionClass,
                                        sortedStageNameTypePairs(memberTypes)
                                                .findFirst()
                                                .get()
                                                .memberName),
                                TYPE_VARIABLE))
                        .build())
                .build());
        return visitorBuilder.build();
    }

    private static List<MethodSpec> generateMemberVisitMethods(Map<FieldDefinition, TypeName> memberTypes) {
        return memberTypes.entrySet().stream()
                .map(entry -> {
                    String variableName = variableName();
                    return MethodSpec.methodBuilder(visitMethodName(sanitizeUnknown(
                                    entry.getKey().getFieldName().get())))
                            .addJavadoc(Javadoc.render(
                                            entry.getKey().getDocs(),
                                            entry.getKey().getDeprecated())
                                    .map(rendered -> CodeBlock.of("$L", rendered))
                                    .orElseGet(() -> CodeBlock.builder().build()))
                            .addAnnotations(ConjureAnnotations.deprecation(
                                    entry.getKey().getDeprecated()))
                            .addModifiers(Modifier.PUBLIC, Modifier.ABSTRACT)
                            .addParameter(ParameterSpec.builder(entry.getValue(), variableName)
                                    .build())
                            .returns(TYPE_VARIABLE)
                            .build();
                })
                .collect(Collectors.toList());
    }

    /** Generates a builder class for the given {@code visitor} class. */
    private static TypeSpec generateVisitorBuilder(
            ClassName enclosingClass,
            ClassName visitor,
            ClassName visitorBuilder,
            Map<FieldDefinition, TypeName> memberTypeMap,
            Options options) {
        TypeVariableName visitResultType = TypeVariableName.get("T");
        return TypeSpec.classBuilder(visitorBuilder)
                .addModifiers(Modifier.PRIVATE, Modifier.STATIC, Modifier.FINAL)
                .addTypeVariable(visitResultType)
                .addSuperinterfaces(allVisitorBuilderStages(enclosingClass, memberTypeMap, visitResultType))
                .addFields(allVisitorBuilderFields(memberTypeMap, visitResultType, options))
                .addMethods(allVisitorBuilderSetters(enclosingClass, visitResultType, memberTypeMap, options))
                .addMethod(builderBuildMethod(visitor, visitResultType, memberTypeMap, options))
                .build();
    }

    /**
     * Generates setter methods for the visitor builder on the following format.
     *
     * <pre>
     * NextMemberStage&lt;T&gt; memberName(Function&lt;MemberType, T&gt; memberVisitor) {
     *     this.memberVisitor = memberVisitor;
     *     return this;
     * }
     * </pre>
     */
    private static List<MethodSpec> allVisitorBuilderSetters(
            ClassName enclosingClass,
            TypeName visitResultType,
            Map<FieldDefinition, TypeName> memberTypeMap,
            Options options) {
        ImmutableList.Builder<MethodSpec> setterMethods = ImmutableList.builder();
        Stream<NameTypeMetadata> memberTypes = sortedStageNameTypePairs(memberTypeMap);
        PeekingIterator<NameTypeMetadata> memberIter = Iterators.peekingIterator(memberTypes.iterator());
        while (memberIter.hasNext()) {
            NameTypeMetadata pair = memberIter.next();
            String nextBuilderStage = memberIter.hasNext() ? memberIter.peek().memberName : COMPLETED;
            ClassName nextVisitorStageClassName = visitorStageInterfaceName(enclosingClass, nextBuilderStage);
            MethodSpec.Builder setterPrototype =
                    visitorBuilderSetterPrototype(pair, visitResultType, nextVisitorStageClassName, options);
            setterMethods.add(setterPrototype
                    .addModifiers(Modifier.PUBLIC)
                    .addAnnotation(Override.class)
                    .addStatement(
                            "$L",
                            Expressions.requireNonNull(
                                    visitorFieldName(pair.memberName),
                                    String.format("%s cannot be null", visitorFieldName(pair.memberName))))
                    .addStatement("this.$1L = $1L", visitorFieldName(pair.memberName))
                    .addStatement("return this")
                    .build());
            if (NameTypeMetadata.UNKNOWN.equals(pair)) {
                setterMethods.addAll(unknownSpecificVisitorSetters(
                        enclosingClass, visitResultType, nextVisitorStageClassName, options));
            }
        }
        return setterMethods.build();
    }

    private static List<MethodSpec> unknownSpecificVisitorSetters(
            ClassName enclosingClass, TypeName visitResultType, ClassName nextVisitorStageClassName, Options options) {
        ImmutableList.Builder<MethodSpec> methods = ImmutableList.builder();
        String lambdaParams = options.unionsWithUnknownValues()
                ? String.format("(%s, _%s)", UNKNOWN_TYPE_PARAM_NAME, UNKNOWN_VALUE_PARAM_NAME)
                : UNKNOWN_TYPE_PARAM_NAME;

        if (options.unionsWithUnknownValues()) {
            // Allow providing the old unknown visitor
            String visitorName = visitorFieldName("unknown");
            methods.add(MethodSpec.methodBuilder("unknown")
                    .addModifiers(Modifier.PUBLIC)
                    .addAnnotation(Override.class)
                    .addParameter(ParameterSpec.builder(
                                    ParameterizedTypeName.get(
                                            ClassName.get(Function.class),
                                            UNKNOWN_MEMBER_TYPE.annotated(AnnotationSpec.builder(Safe.class)
                                                    .build()),
                                            visitResultType),
                                    visitorName)
                            .addAnnotation(Nonnull.class)
                            .build())
                    .returns(ParameterizedTypeName.get(nextVisitorStageClassName, visitResultType))
                    .addStatement(
                            "$L",
                            Expressions.requireNonNull(visitorName, String.format("%s cannot be null", visitorName)))
                    .addStatement(
                            "this.$1N = $2L -> $1N.apply($3N)", visitorName, lambdaParams, UNKNOWN_TYPE_PARAM_NAME)
                    .addStatement("return this")
                    .build());
        }

        // Throw on unknown
        methods.add(visitorBuilderUnknownThrowPrototype(visitResultType, nextVisitorStageClassName)
                .addModifiers(Modifier.PUBLIC)
                .addAnnotation(Override.class)
                .addStatement(
                        "this.$N = $L -> { throw new $T($S, $T.of($S, $N)); }",
                        visitorFieldName("unknown"),
                        lambdaParams,
                        SafeIllegalArgumentException.class,
                        "Unknown variant of the '" + enclosingClass.simpleName() + "' union",
                        SafeArg.class,
                        UNKNOWN_TYPE_PARAM_NAME,
                        UNKNOWN_TYPE_PARAM_NAME)
                .addStatement("return this")
                .build());

        return methods.build();
    }

    /**
     * Generates the build method for the visitor builder. The result looks as follows:
     *
     * <pre>
     * Visitor&lt;T&gt; build() {
     *     return new Visitor&lt;T&gt;() {
     *         [methods delegating to the various visitor function objects]
     *     }
     * }
     * </pre>
     */
    private static MethodSpec builderBuildMethod(
            ClassName visitorClass,
            TypeName visitResultType,
            Map<FieldDefinition, TypeName> memberTypeMap,
            Options options) {
        MethodSpec.Builder builder = MethodSpec.methodBuilder("build")
                .returns(ParameterizedTypeName.get(visitorClass, visitResultType))
                .addModifiers(Modifier.PUBLIC)
                .addAnnotation(Override.class);

        // Add statements to copy over visitor handlers to local immutable variables.
        sortedStageNameTypePairs(memberTypeMap)
                .forEach(nameType -> builder.addStatement(
                        "final $1T $2L = this.$2L",
                        visitorObjectTypeName(nameType, visitResultType, options),
                        visitorFieldName(nameType.memberName)));

        return builder.addStatement(
                        "return $L",
                        TypeSpec.anonymousClassBuilder("")
                                .addSuperinterface(ParameterizedTypeName.get(visitorClass, visitResultType))
                                .addMethods(allDelegatingVisitorMethods(memberTypeMap, visitResultType, options))
                                .build())
                .build();
    }

    /**
     * Generate the implementations of the visitor built by the visitor builder. Each method has the shape
     *
     * <pre>
     * T visitMemberName(MemberType value) {
     *     return memberVisitor.apply(value);
     * }
     * </pre>
     */
    private static List<MethodSpec> allDelegatingVisitorMethods(
            Map<FieldDefinition, TypeName> memberTypeMap, TypeName visitorResultType, Options options) {
        return sortedStageNameTypePairs(memberTypeMap)
                .map(pair -> NameTypeMetadata.UNKNOWN.equals(pair) && options.unionsWithUnknownValues()
                        ? MethodSpec.methodBuilder(visitMethodName(pair.memberName))
                                .addModifiers(Modifier.PUBLIC)
                                .addAnnotation(Override.class)
                                .addParameter(UNKNOWN_MEMBER_TYPE, UNKNOWN_TYPE_PARAM_NAME)
                                .addParameter(UNKNOWN_VALUE_TYPE, UNKNOWN_VALUE_PARAM_NAME)
                                .addStatement(
                                        "return $N.apply($N, $N)",
                                        visitorFieldName(pair.memberName),
                                        UNKNOWN_TYPE_PARAM_NAME,
                                        UNKNOWN_VALUE_PARAM_NAME)
                                .returns(visitorResultType)
                                .build()
                        : MethodSpec.methodBuilder(visitMethodName(pair.memberName))
                                .addModifiers(Modifier.PUBLIC)
                                .addAnnotation(Override.class)
                                .addParameter(pair.type, variableName())
                                .addStatement("return $N.apply($N)", visitorFieldName(pair.memberName), variableName())
                                .returns(visitorResultType)
                                .build())
                .collect(Collectors.toList());
    }

    /** Generates all the interface type names for the different visitor builder stages. */
    private static List<TypeName> allVisitorBuilderStages(
            ClassName enclosingClass, Map<FieldDefinition, TypeName> memberTypeMap, TypeVariableName visitResultType) {
        return Stream.concat(sortedStageNameTypePairs(memberTypeMap).map(p -> p.memberName), Stream.of(COMPLETED))
                .map(stageName -> visitorStageInterfaceName(enclosingClass, stageName))
                .map(stageType -> ParameterizedTypeName.get(stageType, visitResultType))
                .collect(Collectors.toList());
    }

    /**
     * Generate all fields of the Visitor builder, on the following format.
     *
     * <pre>
     * Function&lt;MemberType1, T&gt; member1Visitor;
     * Function&lt;MemberType2, T&gt; member2Visitor;
     * Function&lt;MemberType3, T&gt; member3Visitor;
     * Function&lt;UNKNOWN_MEMBER_TYPE, T&gt; unknownVisitor;
     * </pre>
     */
    private static List<FieldSpec> allVisitorBuilderFields(
            Map<FieldDefinition, TypeName> memberTypeMap, TypeVariableName visitResultType, Options options) {
        return sortedStageNameTypePairs(memberTypeMap)
                .map(field -> FieldSpec.builder(
                                visitorObjectTypeName(field, visitResultType, options),
                                visitorFieldName(field.memberName),
                                Modifier.PRIVATE)
                        .build())
                .collect(Collectors.toList());
    }

    /** Generates the name of the interface of a visitor builder stage. */
    private static ClassName visitorStageInterfaceName(ClassName enclosingClass, String stageName) {
        return enclosingClass.nestedClass(StringUtils.capitalize(stageName) + "StageVisitorBuilder");
    }

    /**
     * Convenience method for generating a {@code Function<MemberType, T>} used for fields and setters of the
     * visitor builder. Special-cases generation of a {@code BiFunction<String, Map<String, Object>, T>} in the case
     * of the new unknownVisitor.
     */
    private static TypeName visitorObjectTypeName(NameTypeMetadata member, TypeName visitResultType, Options options) {
        if (member.type.withoutAnnotations().equals(TypeName.INT)) {
            return ParameterizedTypeName.get(ClassName.get(IntFunction.class), visitResultType);
        } else if (member.type.withoutAnnotations().equals(TypeName.DOUBLE)) {
            return ParameterizedTypeName.get(ClassName.get(DoubleFunction.class), visitResultType);
        } else if (NameTypeMetadata.UNKNOWN.equals(member) && options.unionsWithUnknownValues()) {
            return ParameterizedTypeName.get(
                    ClassName.get(BiFunction.class),
                    UNKNOWN_MEMBER_TYPE.annotated(
                            AnnotationSpec.builder(Safe.class).build()),
                    UNKNOWN_VALUE_TYPE.annotated(
                            ConjureAnnotations.safety(SafetyEvaluator.UNKNOWN_UNION_VARINT_SAFETY)),
                    visitResultType);
        } else {
            return ParameterizedTypeName.get(
                    ClassName.get(Function.class), Primitives.box(member.type), visitResultType);
        }
    }

    /**
     * Generate all interfaces for the various visitor builder stages on the following pattern.
     *
     * <pre>
     * interface Member1Stage&lt;T&gt; { Member2Stage&lt;T&gt; member1(...) }
     * interface Member2Stage&lt;T&gt; { Member3Stage&lt;T&gt; member2(...) }
     * interface Member3Stage&lt;T&gt; { UnknownStage&lt;T&gt; member3(...) }
     * interface UnknownStage&lt;T&gt; { CompletedStage&lt;T&gt; unknown(...) }
     * interface CompletedStage&lt;T&gt; { Visitor&lt;T&gt; build(...) }
     * </pre>
     */
    private static List<TypeSpec> generateVisitorBuilderStageInterfaces(
            ClassName enclosingClass,
            ClassName visitorClass,
            Map<FieldDefinition, TypeName> memberTypes,
            Options options) {
        TypeVariableName visitResultType = TypeVariableName.get("T");
        List<TypeSpec> interfaces = new ArrayList<>();
        PeekingIterator<NameTypeMetadata> memberIter =
                Iterators.peekingIterator(sortedStageNameTypePairs(memberTypes).iterator());
        while (memberIter.hasNext()) {
            NameTypeMetadata member = memberIter.next();
            String nextBuilderStageName = memberIter.hasNext() ? memberIter.peek().memberName : COMPLETED;
            ClassName nextStageClassName = visitorStageInterfaceName(enclosingClass, nextBuilderStageName);
            interfaces.add(TypeSpec.interfaceBuilder(visitorStageInterfaceName(enclosingClass, member.memberName))
                    .addTypeVariable(visitResultType)
                    .addModifiers(Modifier.PUBLIC, Modifier.STATIC)
                    .addMethod(visitorBuilderSetterPrototype(member, visitResultType, nextStageClassName, options)
                            .addModifiers(Modifier.PUBLIC, Modifier.ABSTRACT)
                            .build())
                    .addMethods(
                            NameTypeMetadata.UNKNOWN.equals(member)
                                    ? unknownSpecificVisitorPrototypes(visitResultType, nextStageClassName, options)
                                    : ImmutableList.of())
                    .build());
        }
        interfaces.add(TypeSpec.interfaceBuilder(visitorStageInterfaceName(enclosingClass, COMPLETED))
                .addTypeVariable(visitResultType)
                .addModifiers(Modifier.PUBLIC, Modifier.STATIC)
                .addMethod(MethodSpec.methodBuilder("build")
                        .returns(ParameterizedTypeName.get(visitorClass, visitResultType))
                        .addModifiers(Modifier.PUBLIC, Modifier.ABSTRACT)
                        .build())
                .build());
        return interfaces;
    }

    private static ImmutableList<MethodSpec> unknownSpecificVisitorPrototypes(
            TypeVariableName visitResultType, ClassName nextStageClassName, Options options) {
        ImmutableList.Builder<MethodSpec> methods = ImmutableList.builder();

        if (options.unionsWithUnknownValues()) {
            // Allow providing the old unknown visitor
            methods.add(MethodSpec.methodBuilder("unknown")
                    .addModifiers(Modifier.PUBLIC, Modifier.ABSTRACT)
                    .addParameter(ParameterSpec.builder(
                                    ParameterizedTypeName.get(
                                            ClassName.get(Function.class),
                                            UNKNOWN_MEMBER_TYPE.annotated(AnnotationSpec.builder(Safe.class)
                                                    .build()),
                                            visitResultType),
                                    visitorFieldName("unknown"))
                            .addAnnotation(Nonnull.class)
                            .build())
                    .returns(ParameterizedTypeName.get(nextStageClassName, visitResultType))
                    .build());
        }

        // Throw on unknown
        methods.add(visitorBuilderUnknownThrowPrototype(visitResultType, nextStageClassName)
                .addModifiers(Modifier.PUBLIC, Modifier.ABSTRACT)
                .build());

        return methods.build();
    }

    private static Stream<NameTypeMetadata> sortedStageNameTypePairs(Map<FieldDefinition, TypeName> memberTypes) {
        return Stream.concat(
                memberTypes.entrySet().stream()
                        .map(entry -> new NameTypeMetadata(
                                sanitizeUnknown(entry.getKey().getFieldName().get()), entry.getValue()))
                        .sorted(Comparator.comparing(p -> p.memberName)),
                Stream.of(NameTypeMetadata.UNKNOWN));
    }

    private static TypeSpec generateDeserializer(
            ClassName unionClass, ClassName deserializerClass, List<FieldDefinition> memberTypeDefs) {
        boolean useMapOf = memberTypeDefs.size() <= 10;
        // Member types inherited by the deserializer (JsonDeserializer.None) shadow same-named generated classes, and
        // JavaPoet does not account for them. Qualify only the shadowed references.
        boolean unionShadowed = INHERITED_DESERIALIZER_TYPE_NAMES.contains(unionClass.simpleName());
        Function<ClassName, CodeBlock> reference = type -> {
            if (unionShadowed) {
                return CodeBlock.of("$L", type.canonicalName());
            }
            if (!type.equals(unionClass) && INHERITED_DESERIALIZER_TYPE_NAMES.contains(type.simpleName())) {
                return CodeBlock.of("$T.$L", unionClass, type.simpleName());
            }
            return CodeBlock.of("$T", type);
        };
        CodeBlock variants = memberTypeDefs.stream()
                .map(member -> CodeBlock.of(
                        "$S, $L.class",
                        member.getFieldName(),
                        reference.apply(sealedVariantClass(unionClass, member.getFieldName()))))
                .map(entry -> useMapOf ? entry : CodeBlock.of("$T.entry($L)", Map.class, entry))
                .collect(CodeBlock.joining(", "));
        return TypeSpec.classBuilder(deserializerClass)
                .addModifiers(Modifier.STATIC, Modifier.FINAL)
                .superclass(ParameterizedTypeName.get(
                        ClassName.get(ConjureJacksonSupport.UnionDeserializer.class), unionClass))
                .addMethod(MethodSpec.constructorBuilder()
                        .addStatement(
                                "super($L.class, $T.$L($L), $L::new)",
                                reference.apply(unionClass),
                                Map.class,
                                useMapOf ? "of" : "ofEntries",
                                variants,
                                reference.apply(unionClass.nestedClass(SEALED_UNKNOWN_VARIANT_NAME)))
                        .build())
                .build();
    }

    private static Set<String> inheritedMemberTypeNames(Class<?> type) {
        ImmutableSet.Builder<String> names = ImmutableSet.builder();
        for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
            for (Class<?> member : current.getDeclaredClasses()) {
                names.add(member.getSimpleName());
            }
        }
        return names.build();
    }

    /**
     * Generates a prototype for a visitor builder setter that can be turned into an interface method declaration or an
     * implementation of such interface method. The signature of the returned builder is
     *
     * <pre>
     * NextStage&lt;T&gt; memberName(Function&lt;MemberType, T&gt; memberVisitor)
     * </pre>
     */
    private static MethodSpec.Builder visitorBuilderSetterPrototype(
            NameTypeMetadata member, TypeName visitResultType, ClassName nextBuilderStage, Options options) {
        TypeName visitorObject = visitorObjectTypeName(member, visitResultType, options);
        return MethodSpec.methodBuilder(JavaNameSanitizer.sanitize(member.memberName))
                .addParameter(ParameterSpec.builder(visitorObject, visitorFieldName(member.memberName))
                        .addAnnotation(Nonnull.class)
                        .build())
                .returns(ParameterizedTypeName.get(nextBuilderStage, visitResultType));
    }

    private static MethodSpec.Builder visitorBuilderUnknownThrowPrototype(
            TypeName visitResultType, ClassName nextBuilderStage) {
        return MethodSpec.methodBuilder("throwOnUnknown")
                .returns(ParameterizedTypeName.get(nextBuilderStage, visitResultType));
    }

    private static TypeSpec generateBase(
            ClassName baseClass, ClassName visitorClass, Map<FieldDefinition, TypeName> memberTypes, Options options) {
        ClassName unknownWrapperClass = baseClass.peerClass(UNKNOWN_WRAPPER_CLASS_NAME);
        TypeSpec.Builder baseBuilder = TypeSpec.interfaceBuilder(baseClass)
                .addModifiers(Modifier.PRIVATE)
                .addAnnotation(AnnotationSpec.builder(JsonTypeInfo.class)
                        .addMember("use", "JsonTypeInfo.Id.NAME")
                        .addMember("include", "JsonTypeInfo.As.EXISTING_PROPERTY")
                        .addMember("property", "\"type\"")
                        .addMember("visible", "$L", true)
                        .addMember("defaultImpl", "$T.class", unknownWrapperClass)
                        .build());
        if (!memberTypes.isEmpty()) {
            List<AnnotationSpec> subAnnotations = memberTypes.entrySet().stream()
                    .map(entry -> AnnotationSpec.builder(JsonSubTypes.Type.class)
                            .addMember(
                                    "value",
                                    "$T.class",
                                    peerWrapperClass(
                                            baseClass,
                                            sanitizeUnknown(entry.getKey().getFieldName())))
                            .build())
                    .collect(Collectors.toList());
            AnnotationSpec.Builder annotationBuilder = AnnotationSpec.builder(JsonSubTypes.class);
            subAnnotations.forEach(subAnnotation -> annotationBuilder.addMember("value", "$L", subAnnotation));
            baseBuilder.addAnnotation(annotationBuilder.build());
        }
        baseBuilder.addAnnotation(AnnotationSpec.builder(JsonIgnoreProperties.class)
                .addMember("ignoreUnknown", "$L", true)
                .build());
        ParameterizedTypeName parameterizedVisitorClass = ParameterizedTypeName.get(visitorClass, TYPE_VARIABLE);
        ParameterSpec visitor =
                ParameterSpec.builder(parameterizedVisitorClass, "visitor").build();
        baseBuilder.addMethod(MethodSpec.methodBuilder("accept")
                .addTypeVariable(TYPE_VARIABLE)
                .addModifiers(Modifier.PUBLIC, Modifier.ABSTRACT)
                .addParameter(visitor)
                .returns(TYPE_VARIABLE)
                .build());
        if (DoNotLogToStringRendering.from(options).enabled()) {
            baseBuilder.addMethod(dangerousToString()
                    .addModifiers(Modifier.DEFAULT)
                    .addStatement("return toString()")
                    .build());
        }
        return baseBuilder.build();
    }

    @SuppressWarnings("checkstyle:cyclomaticcomplexity")
    private static List<TypeSpec> generateWrapperClasses(
            TypeMapper typeMapper,
            SafetyEvaluator safetyEvaluator,
            Map<com.palantir.conjure.spec.TypeName, TypeDefinition> typesMap,
            ClassName baseClass,
            ClassName visitorClass,
            List<FieldDefinition> memberTypeDefs,
            Options options) {
        NameAllocator methodNames = new NameAllocator();
        memberTypeDefs.forEach(
                member -> methodNames.newName(JavaNameSanitizer.sanitize(sanitizeUnknown(member.getFieldName()))));
        String jsonFactoryName = methodNames.newName("fromJson");
        return memberTypeDefs.stream()
                .map(memberTypeDef -> {
                    boolean isDeprecated = memberTypeDef.getDeprecated().isPresent();
                    FieldName memberName = sanitizeUnknown(memberTypeDef.getFieldName());
                    DoNotLogToStringRendering valueRendering =
                            safetyEvaluator.getUsageTimeSafety(memberTypeDef).equals(Optional.of(LogSafety.DO_NOT_LOG))
                                    ? DoNotLogToStringRendering.from(options)
                                    : DoNotLogToStringRendering.NONE;
                    TypeName memberType = typeMapper.getClassName(memberTypeDef.getType());
                    ClassName wrapperClass = options.sealedUnions()
                            ? sealedVariantClass(baseClass, memberTypeDef.getFieldName())
                            : peerWrapperClass(baseClass, memberName);

                    List<FieldSpec> fields = ImmutableList.of(
                            FieldSpec.builder(memberType, VALUE_FIELD_NAME, Modifier.PRIVATE, Modifier.FINAL)
                                    .build());

                    TypeSpec.Builder typeBuilder = TypeSpec.classBuilder(wrapperClass)
                            .addModifiers(
                                    options.sealedUnions() ? Modifier.PUBLIC : Modifier.PRIVATE,
                                    Modifier.STATIC,
                                    Modifier.FINAL)
                            // Annotation processors use the wire name to discover known union variants.
                            .addAnnotation(AnnotationSpec.builder(JsonTypeName.class)
                                    .addMember(
                                            "value",
                                            "$S",
                                            memberTypeDef.getFieldName().get())
                                    .build())
                            .addFields(fields)
                            .addMethods(generateWrapperConstructors(
                                    wrapperClass,
                                    memberType,
                                    memberTypeDef,
                                    memberName,
                                    typeMapper,
                                    typesMap,
                                    options,
                                    jsonFactoryName))
                            .addMethod(MethodSpec.methodBuilder(options.sealedUnions() ? "type" : "getType")
                                    .addModifiers(Modifier.PRIVATE)
                                    .addAnnotation(getTypeJsonPropertyAnnotation(options))
                                    .addStatement("return $S", memberTypeDef.getFieldName())
                                    .returns(String.class)
                                    .build())
                            .addMethod(MethodSpec.methodBuilder(options.sealedUnions() ? "value" : "getValue")
                                    .addModifiers(options.sealedUnions() ? Modifier.PUBLIC : Modifier.PRIVATE)
                                    .addAnnotation(AnnotationSpec.builder(JsonProperty.class)
                                            .addMember(
                                                    "value",
                                                    "$S",
                                                    memberTypeDef.getFieldName().get())
                                            .build())
                                    .addStatement("return $L", VALUE_FIELD_NAME)
                                    .returns(memberType)
                                    .build());

                    if (options.sealedUnions()) {
                        // Prevent the custom union serializer and deserializer on the sealed base class from being
                        // inherited by concrete variants when delegating directly to a known wrapper.
                        typeBuilder.addAnnotation(typeFirstAnnotation());
                        typeBuilder.addAnnotation(JsonDeserialize.class);
                        typeBuilder.addAnnotation(JsonSerialize.class);
                    }

                    if (!options.sealedUnions() || (options.sealedUnions() && options.sealedUnionVisitors())) {
                        typeBuilder.addMethod(createWrapperAcceptMethod(
                                visitorClass,
                                visitMethodName(memberName.get()),
                                VALUE_FIELD_NAME,
                                isDeprecated,
                                options));
                    }

                    if (options.sealedUnions()) {
                        typeBuilder
                                .superclass(baseClass)
                                .addSuperinterface(baseClass.nestedClass(SEALED_KNOWN_INTERFACE));
                    } else {
                        typeBuilder.addSuperinterface(baseClass);
                    }

                    List<FieldName> wrapperFieldNames = fields.stream()
                            .map(fieldSpec -> FieldName.of(fieldSpec.name()))
                            .toList();
                    typeBuilder
                            .addMethod(MethodSpecs.createEquals(wrapperClass))
                            .addMethod(MethodSpecs.createEqualTo(wrapperClass, fields))
                            .addMethod(MethodSpecs.createHashCode(fields))
                            .addMethod(
                                    options.sealedUnions()
                                            ? createLegacyToStringForSealedUnions(
                                                    baseClass,
                                                    peerWrapperClass(baseClass, memberName),
                                                    wrapperClass,
                                                    valueRendering)
                                            : MethodSpecs.createToString(
                                                    wrapperClass.simpleName(),
                                                    wrapperFieldNames,
                                                    new DoNotLogToStringRendering.Fields(
                                                            wrapperClass,
                                                            Set.copyOf(wrapperFieldNames),
                                                            valueRendering)));
                    if (valueRendering.enabled()) {
                        MethodSpec unredacted = options.sealedUnions()
                                ? createLegacyToStringForSealedUnions(
                                        baseClass,
                                        peerWrapperClass(baseClass, memberName),
                                        wrapperClass,
                                        DoNotLogToStringRendering.NONE)
                                : MethodSpecs.createToString(wrapperClass.simpleName(), wrapperFieldNames);
                        typeBuilder.addMethod(dangerousToString()
                                .addAnnotation(Override.class)
                                .addCode(unredacted.code())
                                .build());
                    }
                    return typeBuilder.build();
                })
                .collect(Collectors.toList());
    }

    private static List<MethodSpec> generateWrapperConstructors(
            ClassName wrapperClass,
            TypeName memberType,
            FieldDefinition memberTypeDef,
            FieldName memberName,
            TypeMapper typeMapper,
            Map<com.palantir.conjure.spec.TypeName, TypeDefinition> typesMap,
            Options options,
            String jsonFactoryName) {
        ParameterSpec.Builder jsonParameter = ParameterSpec.builder(memberType, VALUE_FIELD_NAME)
                .addAnnotation(wrapperConstructorParameterAnnotation(memberTypeDef, typeMapper, typesMap, options))
                .addAnnotations(deserializationAnnotationForSets(memberTypeDef, options))
                .addAnnotation(Nonnull.class);
        CodeBlock checkNotNull =
                Expressions.requireNonNull(VALUE_FIELD_NAME, String.format("%s cannot be null", memberName.get()));
        Type type = memberTypeDef.getType();
        if (hasOwnedCollection(type, options)) {
            if (type.accept(TypeVisitor.IS_MAP)) {
                jsonParameter.addAnnotation(JacksonAnnotations.ownedContainer());
            }
            MethodSpec.Builder jsonFactory = MethodSpec.methodBuilder(jsonFactoryName)
                    .addModifiers(Modifier.PRIVATE, Modifier.STATIC)
                    .addAnnotation(ConjureAnnotations.propertiesJsonCreator())
                    .addParameter(jsonParameter.build())
                    .returns(wrapperClass)
                    .addStatement("$L", checkNotNull);
            if (type.accept(TypeVisitor.IS_SET) && options.nonNullCollections()) {
                jsonFactory.addCode(Expressions.requireNonNullElements(VALUE_FIELD_NAME));
            }
            return List.of(
                    MethodSpec.constructorBuilder()
                            .addModifiers(Modifier.PRIVATE)
                            .addParameter(memberType, VALUE_FIELD_NAME)
                            .addStatement(
                                    "this.$1L = $2T.$3L($1L)",
                                    VALUE_FIELD_NAME,
                                    Collections.class,
                                    type.accept(TypeVisitor.IS_MAP) ? "unmodifiableMap" : "unmodifiableSet")
                            .build(),
                    jsonFactory
                            .addStatement("return new $T($L)", wrapperClass, VALUE_FIELD_NAME)
                            .build());
        }
        return List.of(MethodSpec.constructorBuilder()
                .addModifiers(Modifier.PRIVATE)
                .addAnnotation(ConjureAnnotations.propertiesJsonCreator())
                .addParameter(jsonParameter.build())
                .addStatement("$L", checkNotNull)
                .addStatement(createConstructor(memberTypeDef.getType(), options))
                .build());
    }

    private static boolean hasOwnedCollection(Type type, Options options) {
        return options.sealedUnions()
                && options.defensiveCollections()
                && (type.accept(TypeVisitor.IS_MAP) || type.accept(TypeVisitor.IS_SET));
    }

    private static AnnotationSpec typeFirstAnnotation() {
        return AnnotationSpec.builder(JsonPropertyOrder.class)
                .addMember("value", "$S", "type")
                .build();
    }

    private static AnnotationSpec getTypeJsonPropertyAnnotation(Options options) {
        AnnotationSpec.Builder builder = AnnotationSpec.builder(JsonProperty.class);
        if (!options.sealedUnions()) {
            builder.addMember("value", "$S", "type");
        }
        return builder.addMember("index", "$L", 0).build();
    }

    private static Iterable<AnnotationSpec> deserializationAnnotationForSets(FieldDefinition field, Options options) {
        if (field.getType().accept(TypeVisitor.IS_SET)) {
            if (options.sealedUnions() && options.defensiveCollections()) {
                return List.of(JacksonAnnotations.ownedContainer());
            }
            return List.of(AnnotationSpec.builder(JsonDeserialize.class)
                    .addMember("as", "$T.class", LinkedHashSet.class)
                    .build());
        }
        return List.of();
    }

    private static AnnotationSpec wrapperConstructorParameterAnnotation(
            FieldDefinition field,
            TypeMapper typeMapper,
            Map<com.palantir.conjure.spec.TypeName, TypeDefinition> typesMap,
            Options options) {
        AnnotationSpec.Builder builder = AnnotationSpec.builder(JsonSetter.class)
                .addMember("value", "$S", field.getFieldName().get());
        Type dealiased = TypeFunctions.toConjureTypeWithoutAliases(field.getType(), typesMap);
        if (dealiased.accept(DefaultableTypeVisitor.INSTANCE)) {
            builder.addMember("nulls", "$T.AS_EMPTY", Nulls.class);
            // We only need to restrict nulls by annotations on Maps, the other collections have non-null constructors
            if (options.defensiveCollections()
                    && options.nonNullCollections()
                    && field.getType().accept(TypeVisitor.IS_MAP)) {
                if (TypeFunctions.isOptionalInnerType(dealiased, typeMapper)) {
                    builder.addMember("contentNulls", "$T.AS_EMPTY", Nulls.class);
                } else {
                    builder.addMember("contentNulls", "$T.FAIL", Nulls.class);
                }
            }
        }
        return builder.build();
    }

    @SuppressWarnings("checkstyle:cyclomaticcomplexity")
    private static TypeSpec generateUnknownWrapper(ClassName baseClass, ClassName visitorClass, Options options) {
        ParameterizedTypeName genericMapType = ParameterizedTypeName.get(Map.class, String.class, Object.class);
        ParameterizedTypeName genericHashMapType = ParameterizedTypeName.get(HashMap.class, String.class, Object.class);
        ParameterSpec typeParameter = ParameterSpec.builder(String.class, "type")
                .addAnnotation(Nonnull.class)
                .build();
        ParameterSpec annotatedTypeParameter = ParameterSpec.builder(UNKNOWN_MEMBER_TYPE, "type")
                .addAnnotation(AnnotationSpec.builder(JsonProperty.class)
                        .addMember("value", "\"type\"")
                        .build())
                .build();

        ClassName wrapperClass = options.sealedUnions()
                ? baseClass.nestedClass(SEALED_UNKNOWN_VARIANT_NAME)
                : baseClass.peerClass(UNKNOWN_WRAPPER_CLASS_NAME);
        List<FieldSpec> fields = ImmutableList.of(
                FieldSpec.builder(UNKNOWN_MEMBER_TYPE, "type", Modifier.PRIVATE, Modifier.FINAL)
                        .build(),
                FieldSpec.builder(genericMapType, VALUE_FIELD_NAME, Modifier.PRIVATE, Modifier.FINAL)
                        .build());
        TypeSpec.Builder typeBuilder = TypeSpec.classBuilder(wrapperClass)
                .addModifiers(
                        options.sealedUnions() ? Modifier.PUBLIC : Modifier.PRIVATE, Modifier.STATIC, Modifier.FINAL)
                .addFields(fields)
                .addMethod(MethodSpec.constructorBuilder()
                        .addModifiers(Modifier.PRIVATE)
                        .addAnnotation(ConjureAnnotations.propertiesJsonCreator())
                        .addParameter(annotatedTypeParameter)
                        .addStatement("this($N, new $T())", typeParameter, genericHashMapType)
                        .build())
                .addMethod(MethodSpec.constructorBuilder()
                        .addModifiers(Modifier.PRIVATE)
                        .addParameter(typeParameter)
                        .addParameter(ParameterSpec.builder(genericMapType, VALUE_FIELD_NAME)
                                .addAnnotation(Nonnull.class)
                                .build())
                        .addStatement("$L", Expressions.requireNonNull(typeParameter.name(), "type cannot be null"))
                        .addStatement(
                                "$L",
                                Expressions.requireNonNull(
                                        VALUE_FIELD_NAME, String.format("%s cannot be null", VALUE_FIELD_NAME)))
                        .addStatement("this.$1N = $1N", typeParameter)
                        .addStatement("this.$1L = $1L", VALUE_FIELD_NAME)
                        .build())
                .addMethod(MethodSpec.methodBuilder(options.sealedUnions() ? "type" : "getType")
                        .addModifiers(options.sealedUnions() ? Modifier.PUBLIC : Modifier.PRIVATE)
                        .addAnnotation(
                                AnnotationSpec.builder(JsonProperty.class).build())
                        .addStatement("return type")
                        .returns(UNKNOWN_MEMBER_TYPE)
                        .build())
                .addMethod(MethodSpec.methodBuilder(options.sealedUnions() ? "value" : "getValue")
                        .addModifiers(options.sealedUnions() ? Modifier.PUBLIC : Modifier.PRIVATE)
                        .addAnnotation(
                                AnnotationSpec.builder(JsonAnyGetter.class).build())
                        .addStatement("return $L", VALUE_FIELD_NAME)
                        .returns(genericMapType)
                        .build())
                .addMethod(MethodSpec.methodBuilder("put")
                        .addModifiers(Modifier.PRIVATE)
                        .addParameter(String.class, "key")
                        .addParameter(Object.class, "val")
                        .addAnnotation(
                                AnnotationSpec.builder(JsonAnySetter.class).build())
                        .addStatement("$L.put(key, val)", VALUE_FIELD_NAME)
                        .build());

        if (options.sealedUnions()) {
            typeBuilder.addAnnotation(typeFirstAnnotation());
            typeBuilder.addAnnotation(JsonDeserialize.class);
            typeBuilder.addAnnotation(JsonSerialize.class);
        }

        if (!options.sealedUnions() || (options.sealedUnions() && options.sealedUnionVisitors())) {
            typeBuilder.addMethod(createWrapperAcceptMethod(
                    visitorClass, VISIT_UNKNOWN_METHOD_NAME, typeParameter.name(), false, options));
        }

        if (options.sealedUnions()) {
            typeBuilder.superclass(baseClass);
        } else {
            typeBuilder.addSuperinterface(baseClass);
        }

        typeBuilder
                .addMethod(MethodSpecs.createEquals(wrapperClass))
                .addMethod(MethodSpecs.createEqualTo(wrapperClass, fields))
                .addMethod(MethodSpecs.createHashCode(fields))
                .addMethod(
                        options.sealedUnions()
                                ? createLegacyToStringForSealedUnions(
                                        baseClass,
                                        baseClass.peerClass(UNKNOWN_WRAPPER_CLASS_NAME),
                                        wrapperClass,
                                        DoNotLogToStringRendering.NONE)
                                : MethodSpecs.createToString(
                                        wrapperClass.simpleName(),
                                        fields.stream()
                                                .map(fieldSpec -> FieldName.of(fieldSpec.name()))
                                                .toList()));
        return typeBuilder.build();
    }

    private static MethodSpec createWrapperAcceptMethod(
            ClassName visitorClass, String visitMethodName, String valueName, boolean isDeprecated, Options options) {
        ParameterizedTypeName parameterizedVisitorClass = ParameterizedTypeName.get(visitorClass, TYPE_VARIABLE);
        ParameterSpec visitor =
                ParameterSpec.builder(parameterizedVisitorClass, "visitor").build();
        MethodSpec.Builder methodBuilder = MethodSpec.methodBuilder("accept")
                .addAnnotation(Override.class)
                .addModifiers(Modifier.PUBLIC)
                .addTypeVariable(TYPE_VARIABLE)
                .addParameter(visitor)
                .returns(TYPE_VARIABLE);
        if (visitMethodName.equals(VISIT_UNKNOWN_METHOD_NAME) && options.unionsWithUnknownValues()) {
            methodBuilder.addStatement(
                    "return $N.$N($N, $L)",
                    visitor,
                    visitMethodName,
                    "type",
                    CodeBlock.of("$N.get($N)", VALUE_FIELD_NAME, "type"));
        } else {
            methodBuilder.addStatement("return $N.$N($N)", visitor, visitMethodName, valueName);
        }
        if (isDeprecated) {
            methodBuilder.addAnnotation(AnnotationSpec.builder(SuppressWarnings.class)
                    .addMember("value", "$S", "deprecation")
                    .build());
        }
        return methodBuilder.build();
    }

    private static ClassName wrapperClass(ClassName unionClass, FieldName memberTypeName) {
        return ClassName.get(
                unionClass.packageName(),
                unionClass.simpleName(),
                StringUtils.capitalize(memberTypeName.get()) + "Wrapper");
    }

    private static ClassName peerWrapperClass(ClassName peerClass, FieldName memberTypeName) {
        return peerClass.peerClass(StringUtils.capitalize(memberTypeName.get()) + "Wrapper");
    }

    private static ClassName sealedVariantClass(ClassName unionClass, FieldName memberTypeName) {
        return sealedVariantClass(unionClass, memberTypeName.get());
    }

    private static ClassName sealedVariantClass(ClassName unionClass, String memberTypeName) {
        return ClassName.get(
                unionClass.packageName(),
                unionClass.simpleName(),
                // Sanitize "Known" and "Unknown". Not sanitizing Java reserved names, since these are valid for classes
                // Also need to guard against union class name
                StringUtils.capitalize(sanitizeReserved(unionClass.simpleName(), memberTypeName)));
    }

    private static String visitMethodName(String fieldName) {
        return "visit" + StringUtils.capitalize(fieldName);
    }

    private static String visitorFieldName(String memberName) {
        return memberName + "Visitor";
    }

    private static String variableName() {
        return "value";
    }

    private static String sanitizeUnknown(String input) {
        return "unknown".equalsIgnoreCase(input) ? input + '_' : input;
    }

    private static FieldName sanitizeUnknown(FieldName input) {
        return "unknown".equalsIgnoreCase(input.get()) ? FieldName.of(input.get() + '_') : input;
    }

    private static String sanitizeReserved(String unionClass, String input) {
        return unionClass.equalsIgnoreCase(input)
                        || "unknown".equalsIgnoreCase(input)
                        || "known".equalsIgnoreCase(input)
                ? input + '_'
                : input;
    }

    private UnionGenerator() {}

    private static final class NameTypeMetadata {
        private final String memberName;
        private final TypeName type;

        static final NameTypeMetadata UNKNOWN = new NameTypeMetadata("unknown", UNKNOWN_MEMBER_TYPE);

        private NameTypeMetadata(String memberName, TypeName type) {
            this.memberName = memberName;
            this.type = type;
        }
    }

    private static CodeBlock createConstructor(Type type, Options options) {
        if (options.defensiveCollections() && type.accept(TypeVisitor.IS_LIST)) {
            CollectionType collectionType = CollectionType.from(type, options);
            return CodeBlock.of(
                    "this.$1L = $2T.unmodifiableList($2T.$3L($1L))",
                    VALUE_FIELD_NAME,
                    ConjureCollections.class,
                    collectionType.getConjureCollectionStaticFactoryMethod());
        }

        if (options.defensiveCollections() && type.accept(TypeVisitor.IS_SET)) {
            CollectionType collectionType = CollectionType.from(type, options);
            return CodeBlock.of(
                    "this.$1L = $2T.unmodifiableSet($3T.$4L($1L))",
                    VALUE_FIELD_NAME,
                    Collections.class,
                    ConjureCollections.class,
                    collectionType.getConjureCollectionStaticFactoryMethod());
        }

        if (options.defensiveCollections() && type.accept(TypeVisitor.IS_MAP)) {
            return CodeBlock.of(
                    "this.$1L = $2T.unmodifiableMap(new $3T<>($1L))",
                    VALUE_FIELD_NAME,
                    Collections.class,
                    LinkedHashMap.class);
        }

        return CodeBlock.of("this.$1L = $1L", VALUE_FIELD_NAME);
    }
}
