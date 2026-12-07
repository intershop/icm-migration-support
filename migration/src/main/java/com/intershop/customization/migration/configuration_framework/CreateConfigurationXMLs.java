package com.intershop.customization.migration.configuration_framework;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.slf4j.LoggerFactory;

import com.intershop.customization.migration.common.MigrationContext;
import com.intershop.customization.migration.common.MigrationPreparer;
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
                Files.walk(cartridgeConfigClusterDir)
                     .filter(Files::isRegularFile)
                     .filter(this::shouldMigrate)
                     .forEach(p -> {
                            // "**/config/cluster/*.properties"
                            configurationXMLBuilder.addLine(null, p.toString());
                     });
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
                Files.walk(cartridgeConfigDomainsDir)
                     .filter(Files::isRegularFile)
                     .filter(this::shouldMigrate)
                     .forEach(p -> {
                            String domainName = p.getName(cartridgeConfigDomainsDir.getNameCount()).toString();
                            LOGGER.trace("CreateConfigurationXMLs, reading domainName '{}' as {}th of path '{}'", domainName, cartridgeConfigDomainsDir.getNameCount(), p.toString());
                            // "config/domains/{domainName}/*.properties"
                            String propertiesFileWithPathForConfigurationXML = "config" + File.separator + "domains" + File.separator + p.toString();
                            configurationXMLBuilder.addLine(domainName, propertiesFileWithPathForConfigurationXML);
                     });
            }

            if(configurationXMLBuilder.getGeneratedEntriesCount() > 0)
            {
                Path configurationXMLFile = cartridgeConfigDir.resolve("configuration.xml");
                Path alternateConfigurationXMLFile = cartridgeConfigDir.resolve("configuration.tool-generated.xml");

                if(configurationXMLFile.toFile().exists())
                {
                    String msg = "Generating unused " + alternateConfigurationXMLFile.getFileName() + " for cartridge " + cartridgeName + ", because " + configurationXMLFile + " already exists. Please merge " + alternateConfigurationXMLFile.getFileName() + " into " + configurationXMLFile.getFileName() + " manually!";
                    context.recordWarning(migrationSubject, OperationType.CREATE, configurationXMLFile, configurationXMLFile, msg);

                    LOGGER.warn(msg);

                    configurationXMLFile = alternateConfigurationXMLFile;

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
                    Files.createFile(configurationXMLFile);
                }

                FileUtils.writeLines(configurationXMLFile, 
                    configurationXMLBuilder.generateConfigXML());
            }
            else
            {
                LOGGER.info("No configuration.xml created for cartridge {} because no properties files were found.", cartridgeName);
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
}
