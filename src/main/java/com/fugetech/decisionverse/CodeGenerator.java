package com.fugetech.decisionverse;

import com.baomidou.mybatisplus.generator.FastAutoGenerator;
import com.baomidou.mybatisplus.generator.config.OutputFile;
import com.baomidou.mybatisplus.generator.config.rules.DbColumnType;
import com.baomidou.mybatisplus.generator.config.rules.NamingStrategy;
import com.baomidou.mybatisplus.generator.engine.FreemarkerTemplateEngine;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Repository;

import java.sql.Types;
import java.util.Collections;
import java.util.Scanner;

/**
 * MyBatis-Plus 代码生成器（3.5+ FastAutoGenerator）。
 * <p>
 * 可通过环境变量覆盖数据源：DB_URL / DB_USER / DB_PASSWORD
 */
public class CodeGenerator {

    public static void main(String[] args) {
        String projectPath = System.getProperty("user.dir");
        String url = envOr("DB_URL",
                "jdbc:mysql://127.0.0.1:3306/decision_verse?serverTimezone=Asia/Shanghai&useUnicode=true&characterEncoding=UTF-8&useSSL=false&allowPublicKeyRetrieval=true&zeroDateTimeBehavior=convertToNull");
        String username = envOr("DB_USER", "root");
        String password = envOr("DB_PASSWORD", "");

        String inputModule = scanner("模块名(直接回车则使用 decisionverse)");
        final String moduleName = StringUtils.isBlank(inputModule) ? "decisionverse" : inputModule;
        final String tables = scanner("表名，多个英文逗号分割");

        FastAutoGenerator.create(url, username, password)
                .globalConfig(builder -> builder
                        .author(System.getProperty("user.name"))
                        .outputDir(projectPath + "/src/main/java")
                        .disableOpenDir())
                .dataSourceConfig(builder -> builder.typeConvertHandler((globalConfig, typeRegistry, metaInfo) -> {
                    int typeCode = metaInfo.getJdbcType().TYPE_CODE;
                    if (typeCode == Types.TIMESTAMP || typeCode == Types.DATE || typeCode == Types.TIME) {
                        return DbColumnType.DATE;
                    }
                    return typeRegistry.getColumnType(metaInfo);
                }))
                .packageConfig(builder -> builder
                        .parent("com.fugetech")
                        .moduleName(moduleName)
                        .pathInfo(Collections.singletonMap(OutputFile.xml,
                                projectPath + "/src/main/resources/mapper")))
                .strategyConfig(builder -> builder
                        .addInclude(tables.split(","))
                        .entityBuilder()
                        .formatFileName("%sDO")
                        .enableLombok()
                        .naming(NamingStrategy.underline_to_camel)
                        .columnNaming(NamingStrategy.underline_to_camel)
                        .mapperBuilder()
                        .formatMapperFileName("%sMapper")
                        .formatXmlFileName("%sMapper")
                        .mapperAnnotation(Repository.class)
                        .serviceBuilder()
                        .formatServiceFileName("%sService")
                        .formatServiceImplFileName("%sServiceImpl")
                        .controllerBuilder()
                        .formatFileName("%sController")
                        .enableRestStyle()
                        .enableHyphenStyle())
                .templateEngine(new FreemarkerTemplateEngine())
                .execute();
    }

    private static String envOr(String key, String defaultValue) {
        String value = System.getenv(key);
        return StringUtils.isBlank(value) ? defaultValue : value;
    }

    private static String scanner(String tip) {
        Scanner scanner = new Scanner(System.in);
        System.out.println(tip + ": ");
        if (scanner.hasNextLine()) {
            String ipt = scanner.nextLine();
            return ipt == null ? "" : ipt.trim();
        }
        return "";
    }
}
