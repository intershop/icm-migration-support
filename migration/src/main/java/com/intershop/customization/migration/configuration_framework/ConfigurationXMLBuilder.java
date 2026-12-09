package com.intershop.customization.migration.configuration_framework;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * This method would contain logic to build the XML configuration
 * based on the cartridge name and the provided configuration XML.
* The implementation details are not provided in the original code snippet.
*/

public class ConfigurationXMLBuilder {

    private String cartridgeName = "";

    private List<String> headerLines = new ArrayList<>();
    private List<String> footerLines = new ArrayList<>();
    private List<String> lines = new ArrayList<>();
    private List<String> commonLines = new ArrayList<>();

    // keep the file names already added to the XML
    private Set  <String> domainResources = new HashSet<>();

    private static final String FINDER_DOMAIN_RESOURCE      = "domain-resource";
    private static final String FINDER_CLUSTER_RESOURCE     = "resource";

    private static final String SCOPE_DOMAIN                = "domain";
    private static final String SCOPE_CLUSTER               = "cluster,server,domain";

    private static final String PLACEHOLDER_ENVIRONMENT     ="${environment}";
    private static final String PLACEHOLDER_ENVIRONMENT_TYPE="${environment.type}";
    // LinkedHashSet to keep the order of replacements - e.g. the issue with (pre)production
    private static final Set<String> environments           = new LinkedHashSet<>();

    private static final String PLACEHOLDER_STAGING_SYSTEM_TYPE ="${staging.system.type}";
    private static final Set<String> systemTypes            = new LinkedHashSet<>();

    private String lastDomainName = "Ensure first domain for first line is different than this and a comment <!-- domain ... --> before the first line is created";
    private int resourceCfgEntryCounter = 0;

    // vonfigure the mappings to config XML values
     {
        headerLines.add("<?xml version=\"1.0\" encoding=\"UTF-8\"?>");
        headerLines.add("<configuration-setup>");
        headerLines.add("\t<sets>");
    
        commonLines.add("\t\t<!-- Priorities used by sets: -->");
        commonLines.add("\t\t<!--   Standard ICM priority=  \"30\": finder=\"service\" scope=\"service\", managed service configurations (ServiceConfigurationPOAttributeValuePO table only), see \"Concept - Configuration\" > \"Service Configurations\" -->");
        commonLines.add("\t\t<!--   Standard ICM priority=  \"40\": config/cluster/*.properties -->");
        commonLines.add("\t\t<!--   Standard ICM priority=  \"60\": domain/app/pref/cluster/server-specific properties -->");
        commonLines.add("\t\t<!--   Custom (project):  \"61\"-\"79\": for regular custom properties -->");
        commonLines.add("\t\t<!--   Custom (project):       \"61\": for cluster configuration -->");
        commonLines.add("\t\t<!--   Custom (project):       \"62\": for cluster configuration, environment-type-specific -->");
        commonLines.add("\t\t<!--   Custom (project):       \"63\": for cluster configuration, environment-specific -->");
        commonLines.add("\t\t<!--   Custom (project):       \"64\": for cluster configuration, environment-type-specific and staging-system-type-specific -->");
        commonLines.add("\t\t<!--   Custom (project):       \"65\": for cluster configuration, environment-specific and staging-system-type-specific -->");
        commonLines.add("\t\t<!--   Custom (project):       \"71\": for domain-specifc configuration -->");
        commonLines.add("\t\t<!--   Custom (project):       \"72\": for domain-specifc configuration, environment-type-specific -->");
        commonLines.add("\t\t<!--   Custom (project):       \"73\": for domain-specifc configuration, environment-specific -->");
        commonLines.add("\t\t<!--   Custom (project):       \"74\": for domain-specifc configuration, environment-type-specific and staging-system-type-specific -->");
        commonLines.add("\t\t<!--   Custom (project):       \"75\": for domain-specifc configuration, environment-specific and staging-system-type-specific -->");
        commonLines.add("\t\t<!--   Standard ICM priority=  \"80\": cartridge etest config/cluster/test.properties -->");
        commonLines.add("\t\t<!--   Custom (project):  \"81\"-\"99\": for custom test properties -->");
        commonLines.add("\t\t<!--   Standard ICM priority= \"900\": finder=\"keyvault\", see \"Concept - Configuration\", \"Details About the keyvault Finder\" -->");
        commonLines.add("\t\t<!--   Standard ICM priority=\"1000\": finder=\"system\", system properties (environment variables, JVM options), see \"Concept - Configuration\" > \"Details About the system Finder\" -->");
        commonLines.add("\t\t<!--   Standard ICM priority=\"1001\": finder=\"transient\", transient configuration values -->");
        commonLines.add("\t\t<!--   Custom (project):     \"1001\": for custom properties overwriting system environment variables -->");
        commonLines.add("");
    
        footerLines.add("\t</sets>");
        footerLines.add("</configuration-setup>");
        
        // environment types
        environments.add("development");
        environments.add("integration");
        environments.add("preproduction");
        environments.add("production");
        // environments
        environments.add("test");
        environments.add("testa");
        environments.add("testb");
        environments.add("acceptance");
        environments.add("acceptancea");
        environments.add("acceptanceb");

        // staging system types
        systemTypes.add("none");
        systemTypes.add("editing");
        systemTypes.add("live");
    
    }

    public static final String WARN_STAGING_SYSTEM_TYPE_NONE_USED = "WARN_STAGING_SYSTEM_TYPE_NONE_USED";

    /**
     * Constructor for ConfigurationXMLBuilder.
     * Initializes the cartridge name and clears the (domain specific) and the (not domain related) common lines configuration XML lines 
     *
     * @param cartridgeName - the name of the cartridge for which the configuration XML is being built
     */
    ConfigurationXMLBuilder(String cartridgeName) {

        lines.clear();
        this.cartridgeName = cartridgeName;
    }

    /** gather the data and add a line to the list of configuration xml entries
     * 
     * @param configType - the type of the configuration (e.g. application, transport, etc.)
     * @param domainName - the name of the domain for the configuration, if applicable
     * @param cfgFileName - the name of the configuration file to be added
     * 
     * @return  list of INFO, WARN and ERROR codes or null. Any of:
     *    *          "WARN_STAGING_SYSTEM_TYPE_NONE_USED" - the configuration file name contains "none" as placeholder for the staging system type
     */
    public List<String> addLine(String domainName, String cfgFileName) 
    {
        List<String> returnCodes = null;

        // the domain name for the configuration if given or null if configuration is not domain-specific (cluster wide configuration)
        String xmlDomainName = null;
        if (domainName != null && !domainName.isEmpty() )
        {
            // add a domain if the configuration type requires one
            xmlDomainName = domainName;
        }

        boolean containsPlaceholderEnvironment = false;
        boolean containsPlaceholderStagingSystem = false;

        // Used (only) in case placeholder for "environment" or "environment.type" is used, otherwise null.
        // While cfgFileName contains placeholder for "environment",
        // cfgFileName2 contains placeholder for "environment.type".
        String cfgFileName2 = null;

        // resource file name relative to the cartridge name
        cfgFileName = cfgFileName.replace("\\", "/")
        .replaceFirst("^.*?/" + this.cartridgeName + "/config/", "config/");

        // set variables or environment and staging system type in the file name
        int lastSlash = cfgFileName.lastIndexOf('/');
        int dot = cfgFileName.lastIndexOf('.');
        if (lastSlash >= 0 && dot >= 0 && dot > lastSlash)
        {
            String fileName = cfgFileName.substring(lastSlash + 1, dot);  // pure file name without path and extension
            StringBuilder cfgFileNameWithPlaceholdersEnvironment = new StringBuilder();
            StringBuilder cfgFileNameWithPlaceholdersEnvironmentType = new StringBuilder();
            cfgFileNameWithPlaceholdersEnvironment.append(cfgFileName.substring(0, lastSlash + 1));  // add the path up to the last slash before the file name
            cfgFileNameWithPlaceholdersEnvironmentType.append(cfgFileName.substring(0, lastSlash + 1));  // add the path up to the last slash before the file name
            // split filename at "_", "-" and "." and keep the separators in the resulting array
            String[] splitFileName = fileName.split("((?=_|\\-|\\.)|(?<=_|\\-|\\.))");
            for(String part: splitFileName)
            {
                String part2 = part;

                for(String env: environments)
                {
                    if (part.equals(env))
                    {
                        part  = PLACEHOLDER_ENVIRONMENT;
                        part2 = PLACEHOLDER_ENVIRONMENT_TYPE;
                        containsPlaceholderEnvironment = true;
                    }
                }
                
                for(String sys: systemTypes)
                {
                    if (part.equals(sys))
                    {
                        part  = PLACEHOLDER_STAGING_SYSTEM_TYPE;
                        part2 = part;
                        containsPlaceholderStagingSystem = true;

                        // staging system type == "none": returnCode = WARN_STAGING_SYSTEM_TYPE_NONE_USED
                        if ("none".equals(sys) && (returnCodes == null || !returnCodes.contains(WARN_STAGING_SYSTEM_TYPE_NONE_USED)))
                        {
                            if (returnCodes == null) returnCodes = new ArrayList<>(4);
                            returnCodes.add(WARN_STAGING_SYSTEM_TYPE_NONE_USED);
                        }
                    }
                }
                
                cfgFileNameWithPlaceholdersEnvironment.append(part);
                cfgFileNameWithPlaceholdersEnvironmentType.append(part2);
            }

            cfgFileNameWithPlaceholdersEnvironment.append(cfgFileName.substring(dot));  // add the extension incl. the dot
            cfgFileNameWithPlaceholdersEnvironmentType.append(cfgFileName.substring(dot));  // add the extension incl. the dot

            cfgFileName = cfgFileNameWithPlaceholdersEnvironment.toString();
            cfgFileName2 = cfgFileNameWithPlaceholdersEnvironmentType.toString();
            if (cfgFileName.equals(cfgFileName2))
            {
                cfgFileName2 = null;
            }
        }
        else
        {
            CreateConfigurationXMLs.LOGGER.warn("Unable to determine file name from path '{}': index of last slash = {}, index of dot = {}", cfgFileName, lastSlash, dot);
        }

        // count up priority by domain starting with 60 for each of them
        if (xmlDomainName == null && lastDomainName != null
            || xmlDomainName != null && !xmlDomainName.equals(lastDomainName))
        {
            if (xmlDomainName == null)
            {
                lines.add("\t\t<!-- Cluster Configuration -->");
            }
            else
            {
                lines.add("\t\t<!-- Domain: " + xmlDomainName + " -->");
            }

            domainResources = new HashSet<>();
        }        

        if(!domainResources.contains(cfgFileName))
        {   
            int priority = calcPriority(xmlDomainName, containsPlaceholderEnvironment, /* containsPlaceholderEnvironmentType */ false, containsPlaceholderStagingSystem);
            lines.add(generateLine(
                xmlDomainName, 
                cfgFileName, 
                priority,
                this.cartridgeName, 
                false));
            // to ensure the file name is unique in the domain
            // (using variables they can get multiple)
            domainResources.add(cfgFileName);
        }

        if(cfgFileName2 != null && !domainResources.contains(cfgFileName2))
        {   
            int priority = calcPriority(xmlDomainName, /* containsPlaceholderEnvironment */ false, /* containsPlaceholderEnvironmentType */ true, containsPlaceholderStagingSystem);
            lines.add(generateLine(
                xmlDomainName, 
                cfgFileName2, 
                priority,
                this.cartridgeName, 
                false));
            // to ensure the file name is unique in the domain
            // (using variables they can get multiple)
            domainResources.add(cfgFileName2);
        }

        lastDomainName = xmlDomainName;

        return returnCodes;
    }

    /**
     * Returns the priority.
     * See configuration.xml: <set finder="..." scope="..." resourceName="..." priority="{priority}" />
     * Custom (project):  "61"-"79": for regular custom properties
     * Custom (project):       "61": for cluster configuration
     * Custom (project):       "62": for cluster configuration, environment-type-specific
     * Custom (project):       "63": for cluster configuration, environment-specific
     * Custom (project):       "64": for cluster configuration, environment-type-specific and staging-system-type-specific
     * Custom (project):       "65": for cluster configuration, environment-specific and staging-system-type-specific
     * Custom (project):       "71": for domain-specifc configuration
     * Custom (project):       "72": for domain-specifc configuration, environment-type-specific
     * Custom (project):       "73": for domain-specifc configuration, environment-specific
     * Custom (project):       "74": for domain-specifc configuration, environment-type-specific and staging-system-type-specific
     * Custom (project):       "75": for domain-specifc configuration, environment-specific and staging-system-type-specific -->
     * 
     * @param xmlDomainName  the domain name for the configuration if given or null if configuration is not domain-specific (cluster wide configuration)
     * @param containsPlaceholderEnvironment  configuration contains a placeholder for "environment" or "environment.type"
     * @param containsPlaceholderStagingSystem  configuration contains a placeholder for "staging.system.type"
     * @return the increades priority vallue considering the system type values
     */
    private int calcPriority(String xmlDomainName, boolean containsPlaceholderEnvironment, boolean containsPlaceholderEnvironmentType, boolean containsPlaceholderStagingSystem)
    {
        int priority = xmlDomainName == null ? 61 : 71;

        if (containsPlaceholderEnvironment) priority += 2;
        else if (containsPlaceholderEnvironmentType) priority++;

        if (containsPlaceholderStagingSystem) priority += 2;

        return priority;
    }
    /** generates a configuration xml entry referring a configuration property file 
     *
     * @param finder - the filter type for the configuration
     * @param scope - the scope of the configuration
     * @param xmlDomainName - the domain name for the configuration if given or null if configuration is not domain-specific (cluster wide configuration)
     * @param fileName - the name of the configuration file
     * @param priority - the priority of the configuration by domain
     * @param cartridgeName - the name of the cartridge
     * @param required - whether the configuration is required
     * 
     * @return the configuration xml entry
     *  
    */
    private String generateLine(    
        String xmlDomainName, 
        String fileName, 
        int priority,
        String cartridgeName, 
        boolean required)
    {
        // count xml entries to ensure there are convertes resource files
        resourceCfgEntryCounter++;

        String xmlEncodedFileName =
                fileName
                    .replace("&", "&amp;")
                    .replace("<", "&lt;")
                    .replace(">", "&gt;")
                    .replace("\"", "&quot;")
                    .replace("'", "&apos;");

        if (xmlDomainName == null)
        {
            // combine the xml entry
            return new StringBuffer( "\t\t<set")
                .append(" finder=\"").append(FINDER_CLUSTER_RESOURCE)
                .append("\" scope=\"").append(SCOPE_CLUSTER)
                .append("\" resourceName=\"").append(xmlEncodedFileName)
                .append("\" priority=\"").append(priority)
                .append("\" cartridge=\"").append(cartridgeName)
                .append("\" required=\"").append(required)
                .append("\"/>").toString();
        }
        else
        {
            // combine the xml entry
            return new StringBuffer( "\t\t<set")
                .append(" finder=\"").append(FINDER_DOMAIN_RESOURCE)
                .append("\" scope=\"").append(SCOPE_DOMAIN)
                .append("\" domainName=\"" + xmlDomainName)
                .append("\" resourceName=\"").append(xmlEncodedFileName)
                .append("\" priority=\"").append(priority)
                .append("\" cartridge=\"").append(cartridgeName)
                .append("\" required=\"").append(required)
                .append("\"/>").toString();
        }
    }

    /**
     * Generates the configuration XML as a list of strings.
     * This method combines the header, common, domain specific and footer lines
     * with reach line referring a configuration property file.
     *
     * @return a list of strings representing the configuration XML
     */
    public List<String>  generateConfigXML() 
    {
        ArrayList<String>  xmlLines = new ArrayList<>();
        xmlLines.addAll(headerLines);
        xmlLines.addAll(commonLines);
        xmlLines.addAll(lines);
        xmlLines.addAll(footerLines);

        return xmlLines;
    }

    /**
     * Returns the number of generated configuration entries.
     * This there are none, no configuration.xml is needed
     *
     * @return the count of generated configuration entries
     */
    public int getGeneratedEntriesCount() {
        return resourceCfgEntryCounter;
    }

}
