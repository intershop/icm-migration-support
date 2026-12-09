package com.intershop.customization.migration.configuration_framework;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.slf4j.LoggerFactory;

import com.intershop.customization.migration.common.MigrationContext;
import com.intershop.customization.migration.common.MigrationPreparer;
import com.intershop.customization.migration.common.MigrationContext.OperationStatus;
import com.intershop.customization.migration.common.MigrationContext.OperationType;
import com.intershop.customization.migration.utils.FileUtils;

public class CreateConfigurationXMLs implements MigrationPreparer
{

    public static final org.slf4j.Logger LOGGER = LoggerFactory.getLogger(CreateConfigurationXMLs.class);

    /**
     * Migrates a resource with context tracking.
     * It allows recording success, failures, and other metrics.<br/>
     * Actually the directory src/main/resources/resources/{cartridgeName}/config 
     * is left for each carttridge as the .resource files were already moved there by tasks before.
     *
     * @param resource Path to the resource that needs to be migrated,
     * @param context The migration context for tracking operations and their results
     */

    @Override
    public void migrate(Path cartridgeDir, MigrationContext context)
    {
        Path cartridgeName = cartridgeDir.getName(cartridgeDir.getNameCount() - 1);
        ConfigurationXMLBuilder configurationXMLBuilder = new ConfigurationXMLBuilder(cartridgeName.getFileName().toString());
        Path cartridgeConfigDir = cartridgeDir.resolve(
            "src"
            +java.io.File.separator+"main"
            +java.io.File.separator+"resources"
            +java.io.File.separator+"resources")
            .resolve(cartridgeName).resolve("config");
        String migrationSubject = cartridgeName.getFileName().toString();

        LOGGER.debug("Processing cartridge {} in {}.", cartridgeName, cartridgeDir.toFile().getAbsolutePath());

        try
        {
            Path configurationXMLFile = cartridgeConfigDir.resolve("configuration.xml");
            Path alternateConfigurationXMLFile = cartridgeConfigDir.resolve("configuration.tool-generated.xml");
            Path usedConfigurationXMLFile = configurationXMLFile.toFile().exists() ? alternateConfigurationXMLFile : configurationXMLFile;

            //
            // First, check config/cluster for properties files
            //
            Path cartridgeConfigClusterDir = cartridgeConfigDir.resolve("cluster");
            File cartridgeConfigClusterDirFileObject = cartridgeConfigClusterDir.toFile();
            if (!cartridgeConfigClusterDirFileObject.exists())
            {
                LOGGER.debug("path {} does not exist.", cartridgeConfigClusterDir);
            }
            else if (!cartridgeConfigClusterDirFileObject.isDirectory())
            {
                LOGGER.warn("path {} is not a directory.", cartridgeConfigClusterDir);
            }
            else
            {
                LOGGER.debug("Finding properties files in {}.", cartridgeConfigClusterDir);

                try (Stream<Path> files = Files.walk(cartridgeConfigClusterDir))
                {
                    files.filter(Files::isRegularFile)
                         .filter(this::shouldMigrate)
                         .filter(p -> this.shouldMigrateConfigClusterFile(p, cartridgeConfigClusterDir, context, migrationSubject))
                         .forEach(p -> {
                                // "config/cluster/**/*.properties"
                                List<String> returnCodes = configurationXMLBuilder.addLine(null, p.toString());
                                context.recordSuccess(migrationSubject, OperationType.CREATE, p, usedConfigurationXMLFile);
                                processConfigurationXMLBuilderReturnCodes(returnCodes, p, context, migrationSubject);
                         });
                }
            }

            //
            // Second, check config/domains for properties files
            //
            Path cartridgeConfigDomainsDir = cartridgeConfigDir.resolve("domains");
            File cartridgeConfigDomainsDirFileObject = cartridgeConfigDomainsDir.toFile();
            if (!cartridgeConfigDomainsDirFileObject.exists())
            {
                LOGGER.debug("path {} does not exist.", cartridgeConfigDomainsDir);
            }
            else if (!cartridgeConfigDomainsDirFileObject.isDirectory())
            {
                LOGGER.warn("path {} is not a directory.", cartridgeConfigDomainsDir);
            }
            else
            {
                LOGGER.debug("Finding properties files in {}.", cartridgeConfigDomainsDir);

                try (Stream<Path> files = Files.walk(cartridgeConfigDomainsDir))
                {
                    files.filter(Files::isRegularFile)
                         .filter(this::shouldMigrate)
                         .forEach(p -> {
                                String domainName = p.getName(cartridgeConfigDomainsDir.getNameCount()).toString();
                                LOGGER.trace("Reading domainName '{}' as {}th of path '{}'", domainName, cartridgeConfigDomainsDir.getNameCount(), p.toString());
                                // "config/domains/{domainName}/**/*.properties"
                                List<String> returnCodes = configurationXMLBuilder.addLine(domainName, p.toString());
                                context.recordSuccess(migrationSubject, OperationType.CREATE, p, usedConfigurationXMLFile);
                                processConfigurationXMLBuilderReturnCodes(returnCodes, p, context, migrationSubject);
                         });
                }
            }

            //
            // Third, check config/apps for properties files
            //
            Path cartridgeConfigAppsDir = cartridgeConfigDir.resolve("apps");
            File cartridgeConfigAppsDirFileObject = cartridgeConfigAppsDir.toFile();
            if (!cartridgeConfigAppsDirFileObject.exists())
            {
                LOGGER.debug("path {} does not exist.", cartridgeConfigAppsDir);
            }
            else if (!cartridgeConfigAppsDirFileObject.isDirectory())
            {
                LOGGER.warn("path {} is not a directory.", cartridgeConfigAppsDir);
            }
            else
            {
                LOGGER.debug("Finding properties files in {}.", cartridgeConfigAppsDir);

                Set<String> applicationTypeNames = new HashSet<>();

                try (Stream<Path> files = Files.walk(cartridgeConfigAppsDir))
                {
                    files.filter(Files::isRegularFile)
                         .filter(this::shouldMigrate)
                         .forEach(p -> {
                                String applicationTypeName = p.getName(cartridgeConfigAppsDir.getNameCount()).toString();
                                // "config/apps/{applicationTypeName}/**/*.properties"
                                if(!applicationTypeNames.contains(applicationTypeName))
                                {
                                    // Only one warning per applicationType
                                    LOGGER.warn("config/apps/{}/*.properties in cartridge {} will not be processed (like all content of config/apps)! See operation log (operations.jsonl) and see 'Concept - Configuration' for application type properties.", applicationTypeName, cartridgeName);

                                    applicationTypeNames.add(applicationTypeName);
                                }

                                // Record each single file that was not processed
                                context.recordSkipped(migrationSubject, OperationType.CREATE, p, null, "Will not be processed, like all content of config/apps! See 'Concept - Configuration' for application type properties.");
                         });
                }
            }

            //
            // Fourth, check config/*.properties
            //
            File cartridgeConfigDirFileObject = cartridgeConfigDir.toFile();
            if (!cartridgeConfigDirFileObject.exists())
            {
                LOGGER.debug("path {} does not exist.", cartridgeConfigDir);
            }
            else if (!cartridgeConfigDirFileObject.isDirectory())
            {
                LOGGER.warn("path {} is not a directory.", cartridgeConfigDir);
            }
            else
            {
                LOGGER.debug("Finding properties files located directly in {}.", cartridgeConfigDir);

                Set<String> configPropertiesFileNames = new HashSet<>();

                try (Stream<Path> files = Files.list(cartridgeConfigDir))
                {
                    files.filter(Files::isRegularFile)
                         .filter(this::shouldMigrate)
                         .forEach(p -> {
                                String configPropertiesFileName = p.getFileName().toString();
                                // "config/*.properties"
                                if(configPropertiesFileNames.isEmpty())
                                {
                                    // Only one warning for properties files located directly in config directory
                                    LOGGER.warn("Properties files located directly in the config directory of a cartridge are already wired by cartridge core! See operation log (operations.jsonl) and see 'Concept - Configuration' for cartridge configuration finder and application type properties.", cartridgeName);

                                    configPropertiesFileNames.add(configPropertiesFileName);
                                }

                                // Record each single file that was not processed
                                context.recordSkipped(migrationSubject, OperationType.CREATE, p, null, "Properties files located directly in the config directory of a cartridge are already wired by cartridge core! See 'Concept - Configuration' for cartridge configuration finder and application type properties.");
                         });
                }
            }

            //
            // Create configuration.xml (or configuration.tool-generated.xml) from all collected properties files in config/cluster and config/domains
            //
            if(configurationXMLBuilder.getGeneratedEntriesCount() > 0)
            {
                if(configurationXMLFile.toFile().exists())
                {
                    String msg = "Generating unused " + alternateConfigurationXMLFile.getFileName() + " for cartridge " + cartridgeName + ", because " + configurationXMLFile + " already exists. Please merge " + alternateConfigurationXMLFile.getFileName() + " into " + configurationXMLFile.getFileName() + " manually!";
                    context.recordWarning(migrationSubject, OperationType.CREATE, configurationXMLFile, configurationXMLFile, msg);

                    LOGGER.warn(msg);

                    if(alternateConfigurationXMLFile.toFile().exists())
                    {
                        msg = alternateConfigurationXMLFile.getFileName() + " for cartridge " + cartridgeName + " also already exists, it will be overwritten!";
                        context.recordWarning(migrationSubject, OperationType.CREATE, alternateConfigurationXMLFile, alternateConfigurationXMLFile, msg);

                        LOGGER.warn(msg);
                    }
                }
                else
                {
                    LOGGER.info("Generating configuration.xml for cartridge {}.", cartridgeName);
                }

                FileUtils.writeLines(usedConfigurationXMLFile,
                    configurationXMLBuilder.generateConfigXML());

                context.recordSuccess(migrationSubject, OperationType.CREATE, null, usedConfigurationXMLFile);
            }
            else
            {
                LOGGER.info("No configuration.xml created for cartridge {} because no properties files to be wired were found.", cartridgeName);
                //context.recordSkipped(migrationSubject, OperationType.CREATE, null, null, msg);  // Do not create a report for a cartridge without any properties files
            }

        }
        catch(IOException e)
        {
            throw new RuntimeException(e);
        }
    }

    /** returns true if the file is a .resource file to be migrated
     * @param path containing the file name to be verified
     */
    private boolean shouldMigrate(Path path)
    {
        return path.getFileName().toString().endsWith(".properties");
    }

    /** returns false for files that were processed automatically in IS 7.10 but not in ICM 11+ anymore
     *  and should not be wired in configuration.xml.
     *  These files need other processing in ICM 11+.
     *  E.g.:
     *      localization.properties & {locale}.properties,
     *      activecurrencies.properties,
     *      taxdataset.properties,
     *      profanitycheck/global_badwords-{locale}.properties
     * @param path containing the file name to be verified
     */
    private boolean shouldMigrateConfigClusterFile(Path path, Path cartridgeConfigClusterDir, MigrationContext context, String migrationSubject)
    {
        boolean shouldMigrate = true;

        String fileName = path.getFileName().toString();
        String firstConfigSubDirName = path.getNameCount() > cartridgeConfigClusterDir.getNameCount() + 1 ? path.getName(cartridgeConfigClusterDir.getNameCount()).toString() : null;

        // config/cluster/profanitycheck/*.properties or config/cluster/**/global_badwords-*.properties
        if ("profanitycheck".equals(firstConfigSubDirName) || fileName.startsWith("global_badwords-"))
        {
            LOGGER.warn("{} seems to be a profanitycheck badwords file. It is not processed automatically anymore in ICM 11+. It needs to be manually moved to the dbinit/data or dbmigrate/data and processed by DBPrepare (ProfanityCheckPreparer) by adding it into a dbinit and/or migration*.properties.", path);
            context.recordSkipped(migrationSubject, OperationType.CREATE, path, null, "Seems to be a profanitycheck badwords file. It needs to be manually moved to the dbinit/data or dbmigrate/data and processed by DBPrepare (ProfanityCheckPreparer) by adding it into a dbinit and/or migration*.properties.");
            shouldMigrate = false;
        }

        // config/cluster/solrcloud/*
        if ("solrcloud".equals(firstConfigSubDirName))
        {
            LOGGER.warn("Found {}, but config/cluster/solrcloud/ should not exist in ICM 11+. Instead, solr configuration is located at sites/root/1/solrcloud/.", path);
            context.recordSkipped(migrationSubject, OperationType.CREATE, path, null, "config/cluster/solrcloud/ should not exist in ICM 11+. Instead, solr configuration is located at sites/root/1/solrcloud/.");
            shouldMigrate = false;
        }

        // config/cluster/localization.properties or config/cluster/{locale}.properties
        if (fileName.equals("localization.properties") || fileName.matches("[a-z]{2}_[A-Z]{2}\\.properties"))
        {
            LOGGER.warn("{} seems to be a localization properties file. It is not processed automatically anymore in ICM 11+. It needs to be manually moved to the dbinit/data or dbmigrate/data and processed by DBPrepare (LocaleInformationPreparer) by adding it into a dbinit and/or migration*.properties.", path);
            context.recordSkipped(migrationSubject, OperationType.CREATE, path, null, "Seems to be a localization properties file. It is not processed automatically anymore in ICM 11+. It needs to be manually moved to the dbinit/data or dbmigrate/data and processed by DBPrepare (LocaleInformationPreparer) by adding it into a dbinit and/or migration*.properties.");
            shouldMigrate = false;
        }

        // config/cluster/activecurrencies.properties
        if (fileName.equals("activecurrencies.properties"))
        {
            LOGGER.warn("{} seems to be an activecurrencies properties file. It is not processed automatically anymore in ICM 11+. It needs to be manually moved to the dbinit/data or dbmigrate/data and processed by DBPrepare (PrepareActiveCurrencies) by adding it into a dbinit and/or migration*.properties.", path);
            context.recordSkipped(migrationSubject, OperationType.CREATE, path, null, "Seems to be an activecurrencies properties file. It is not processed automatically anymore in ICM 11+. It needs to be manually moved to the dbinit/data or dbmigrate/data and processed by DBPrepare (PrepareActiveCurrencies) by adding it into a dbinit and/or migration*.properties.");
            shouldMigrate = false;
        }

        // config/cluster/taxdataset.properties
        if (fileName.equals("taxdataset.properties"))
        {
            LOGGER.warn("{} seems to be a taxdataset properties file. It is not processed automatically anymore in ICM 11+. It needs to be manually moved to the dbinit/data or dbmigrate/data and processed by DBPrepare (PrepareTaxDataSet) by adding it into a dbinit and/or migration*.properties.", path);
            context.recordSkipped(migrationSubject, OperationType.CREATE, path, null, "Seems to be a taxdataset properties file. It is not processed automatically anymore in ICM 11+. It needs to be manually moved to the dbinit/data or dbmigrate/data and processed by DBPrepare (PrepareTaxDataSet) by adding it into a dbinit and/or migration*.properties.");
            shouldMigrate = false;
        }

        return shouldMigrate;
    }

    protected void processConfigurationXMLBuilderReturnCodes(List<String> returnCodes, Path path, MigrationContext context, String migrationSubject) {
        if (returnCodes != null)
        {
            for (String returnCode : returnCodes)
            {
                switch (returnCode)
                {
                    case ConfigurationXMLBuilder.WARN_STAGING_SYSTEM_TYPE_NONE_USED:
                        LOGGER.warn("{} contains 'none' as placeholder for ${staging.system.type}. Due to issues with the order of resolving placeholders, rename the file, remove the '_none_' part. (In contrast to this, '_editing_' and '_live_' should remain as is!) The file without the ${staging.system.type} needs to be wired in configuration.xml with lower priority, as is done by default when executing 051_CreateConfigurationXML.yml.", path);
                        // using recordOperation with OperationStatus.SUCCESS instead of recordWarning to avoid polluting the Migration Summary Report with warnings (WARN log in console already done by above LOGGER.warn) and log only in structured operation log 'build\migration-report\operations.jsonl', like for recordSkipped
                        context.recordOperation(migrationSubject, OperationType.CREATE, path, null, OperationStatus.SUCCESS, "File contains 'none' as placeholder for ${staging.system.type}. Due to issues with the order of resolving placeholders, rename the file, remove the '_none_' part. (In contrast to this, '_editing_' and '_live_' should remain as is!) The file without the ${staging.system.type} needs to be wired in configuration.xml with lower priority, as is done by default when executing 051_CreateConfigurationXML.yml.");
                        break;
                    default:
                        LOGGER.warn("Unknown return code from ConfigurationXMLBuilder: {}", returnCode);
                        context.recordWarning(migrationSubject, OperationType.CREATE, path, null, "Unknown return code from ConfigurationXMLBuilder: " + returnCode);
                        break;
                }
            }
        }
    }
}
