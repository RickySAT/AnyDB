package anydb.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class MySqlToPostgresConverter
{
    private static final String IDENTIFIER_TOKEN =
            "(?:`(?:``|[^`])+`|\"(?:\"\"|[^\"])+\"|[A-Za-z0-9_$]+)";
    private static final String QUALIFIED_IDENTIFIER =
            IDENTIFIER_TOKEN + "(?:\\s*\\.\\s*" + IDENTIFIER_TOKEN + ")*";

    private static final Pattern LIMIT_OFFSET_COUNT = Pattern.compile(
            "(?i)\\bLIMIT\\s+(\\d+)\\s*,\\s*(\\d+)\\b");
    private static final Pattern CREATE_TABLE = Pattern.compile(
            "(?ims)^\\s*CREATE\\s+TABLE\\s+(?:IF\\s+NOT\\s+EXISTS\\s+)?("
                    + QUALIFIED_IDENTIFIER + ")");
    private static final Pattern ALTER_TABLE = Pattern.compile(
            "(?ims)^\\s*ALTER\\s+TABLE\\s+(" + QUALIFIED_IDENTIFIER + ")\\s+([^;]+);");
    private static final Pattern INDEX_CLAUSE = Pattern.compile(
            "(?is)^ADD\\s+(UNIQUE\\s+)?(?:KEY|INDEX)\\s+(" + IDENTIFIER_TOKEN + ")\\s*(\\(.*\\))$");
    private static final Pattern REFERENCES_TABLE = Pattern.compile(
            "(?is)\\bREFERENCES\\s+(" + QUALIFIED_IDENTIFIER + ")");
    private static final Pattern BACKTICK_IDENTIFIER = Pattern.compile("`((?:``|[^`])*)`");

    public ConversionResult convert(String mysqlSql)
    {
        if( mysqlSql == null || mysqlSql.isBlank( ) )
        {
            throw new IllegalArgumentException( "Paste or load MySQL SQL first." );
        }

        List<String> warnings = new ArrayList<>( );
        List<String> dropOrder = collectDropOrder( mysqlSql, warnings );
        if( !dropOrder.isEmpty( ) )
        {
            warnings.add( "The generated DROP TABLE statements delete existing data in these tables; use only on the intended database." );
            warnings.add( "DROP TABLE may still fail if database objects outside this dump depend on the listed tables." );
        }
        String sql = mysqlSql;

        if( contains( sql, "\\bUNSIGNED\\b" ) )
        {
            warnings.add( "UNSIGNED was removed; review the target column range and constraints." );
            sql = replace( sql, "\\bUNSIGNED\\b", "" );
        }
        if( contains( sql, "\\bON\\s+UPDATE\\s+CURRENT_TIMESTAMP\\b" ) )
        {
            warnings.add( "ON UPDATE CURRENT_TIMESTAMP was removed; use a PostgreSQL trigger if update-time behavior is required." );
            sql = replace( sql, "\\s+ON\\s+UPDATE\\s+CURRENT_TIMESTAMP", "" );
        }
        if( contains( sql, "\\bINSERT\\s+IGNORE\\b" ) )
        {
            warnings.add( "INSERT IGNORE was changed to INSERT; handle conflicts explicitly." );
            sql = replace( sql, "\\bINSERT\\s+IGNORE\\b", "INSERT" );
        }
        if( contains( sql, "\\bREPLACE\\s+INTO\\b" ) )
        {
            warnings.add( "REPLACE INTO was left unchanged; translate it to INSERT ... ON CONFLICT manually." );
        }
        if( contains( sql, "\\bENUM\\s*\\(" ) )
        {
            warnings.add( "MySQL ENUM requires a PostgreSQL enum type or a CHECK constraint; review manually." );
        }
        if( contains( sql, "\\bSET\\s+@\\w+" ) )
        {
            warnings.add( "MySQL session variables are not converted." );
        }
        if( contains( sql, "\\bSET\\s+SQL_MODE\\b" ) )
        {
            warnings.add( "MySQL SET SQL_MODE directives were removed; PostgreSQL has different session settings." );
            sql = replace( sql, "(?im)^[ \\t]*SET\\s+SQL_MODE\\s*=\\s*[^;]*;[ \\t]*", "" );
        }
        if( contains( sql, "\\bREGEXP\\b|\\bRLIKE\\b" ) )
        {
            warnings.add( "REGEXP/RLIKE was converted to PostgreSQL's ~ or !~ operator; review regex behavior differences." );
            sql = replace( sql, "\\s+NOT\\s+(?:REGEXP|RLIKE)\\s+", " !~ " );
            sql = replace( sql, "\\s+(?:REGEXP|RLIKE)\\s+", " ~ " );
        }

        sql = replace( sql, "\\bTINYINT\\s*\\(\\s*1\\s*\\)", "BOOLEAN" );
        if( contains( sql, "\\b(?:TINYINT|SMALLINT|MEDIUMINT|INT|INTEGER|BIGINT)\\s*\\(\\s*\\d+\\s*\\)" ) )
        {
            warnings.add( "MySQL integer display widths were removed; PostgreSQL integer types do not use display widths." );
            sql = replace( sql, "\\bTINYINT\\s*\\(\\s*\\d+\\s*\\)", "SMALLINT" );
            sql = replace( sql, "\\bSMALLINT\\s*\\(\\s*\\d+\\s*\\)", "SMALLINT" );
            sql = replace( sql, "\\bMEDIUMINT\\s*\\(\\s*\\d+\\s*\\)", "INTEGER" );
            sql = replace( sql, "\\b(?:INT|INTEGER)\\s*\\(\\s*\\d+\\s*\\)", "INTEGER" );
            sql = replace( sql, "\\bBIGINT\\s*\\(\\s*\\d+\\s*\\)", "BIGINT" );
        }

        sql = convertBacktickIdentifiers( sql );
        sql = replace( sql, "\\bDATETIME\\b", "TIMESTAMP" );
        sql = replace( sql, "\\bIFNULL\\s*\\(", "COALESCE(" );
        sql = replace( sql, "\\s+AUTO_INCREMENT\\s*=\\s*\\d+", "" );
        sql = replace( sql, "\\bAUTO_INCREMENT\\b", "GENERATED BY DEFAULT AS IDENTITY" );
        sql = replace( sql, "\\s+ENGINE\\s*=\\s*[A-Za-z0-9_]+", "" );
        sql = replace( sql, "\\s+DEFAULT\\s+CHARSET\\s*=\\s*[A-Za-z0-9_]+", "" );
        sql = replace( sql, "\\s+CHARSET\\s*=\\s*[A-Za-z0-9_]+", "" );
        sql = replace( sql, "\\s+COLLATE\\s*=\\s*[A-Za-z0-9_]+", "" );
        sql = convertTimeZoneSettings( sql, warnings );
        sql = convertAlterTableIndexes( sql );
        sql = convertLimitSyntax( sql );
        sql = addDropTables( sql, dropOrder );

        warnings.add( "This is a best-effort text conversion, not a full SQL parser. Review and test the output before use." );
        return new ConversionResult( sql, warnings );
    }

    private List<String> collectDropOrder( String mysqlSql, List<String> warnings )
    {
        Map<String, String> tables = new LinkedHashMap<>( );
        Matcher createMatcher = CREATE_TABLE.matcher( mysqlSql );
        while( createMatcher.find( ) )
        {
            String table = normalizeIdentifierToken( createMatcher.group( 1 ) );
            tables.putIfAbsent( table, table );
        }

        Map<String, Set<String>> childrenByParent = new HashMap<>( );
        Matcher alterMatcher = ALTER_TABLE.matcher( mysqlSql );
        while( alterMatcher.find( ) )
        {
            String child = normalizeIdentifierToken( alterMatcher.group( 1 ) );
            Matcher referenceMatcher = REFERENCES_TABLE.matcher( alterMatcher.group( 2 ) );
            while( referenceMatcher.find( ) )
            {
                String parent = normalizeIdentifierToken( referenceMatcher.group( 1 ) );
                if( tables.containsKey( child ) && tables.containsKey( parent ) && !child.equals( parent ) )
                {
                    childrenByParent.computeIfAbsent( parent, key -> new HashSet<>( ) ).add( child );
                }
            }
        }

        List<String> order = new ArrayList<>( );
        Set<String> visited = new HashSet<>( );
        Set<String> visiting = new HashSet<>( );
        for( String table : tables.keySet( ) )
        {
            appendDropOrder( table, childrenByParent, visited, visiting, order, warnings );
        }
        return order;
    }

    private void appendDropOrder( String table, Map<String, Set<String>> childrenByParent,
                                  Set<String> visited, Set<String> visiting,
                                  List<String> order, List<String> warnings )
    {
        if( visited.contains( table ) )
        {
            return;
        }
        if( !visiting.add( table ) )
        {
            String warning = "A foreign-key cycle was found; generated DROP order may require manual adjustment.";
            if( !warnings.contains( warning ) )
            {
                warnings.add( warning );
            }
            return;
        }

        for( String child : childrenByParent.getOrDefault( table, Set.of( ) ) )
        {
            appendDropOrder( child, childrenByParent, visited, visiting, order, warnings );
        }
        visiting.remove( table );
        if( visited.add( table ) )
        {
            order.add( table );
        }
    }

    private String addDropTables( String sql, List<String> dropOrder )
    {
        if( dropOrder.isEmpty( ) )
        {
            return sql;
        }

        Matcher createMatcher = CREATE_TABLE.matcher( sql );
        if( !createMatcher.find( ) )
        {
            return sql;
        }

        StringBuilder drop = new StringBuilder( "DROP TABLE IF EXISTS " );
        for( int i = 0; i < dropOrder.size( ); i++ )
        {
            if( i > 0 )
            {
                drop.append( ", " );
            }
            drop.append( dropOrder.get( i ) );
        }
        drop.append( ";" ).append( System.lineSeparator( ) ).append( System.lineSeparator( ) );

        int insertionPoint = createMatcher.start( );
        return sql.substring( 0, insertionPoint ) + drop + sql.substring( insertionPoint );
    }

    private String convertBacktickIdentifiers( String sql )
    {
        Matcher matcher = BACKTICK_IDENTIFIER.matcher( sql );
        StringBuffer converted = new StringBuffer( );
        while( matcher.find( ) )
        {
            String identifier = matcher.group( 1 ).replace( "``", "`" ).toLowerCase( Locale.ROOT );
            String replacement = quoteIdentifier( identifier );
            matcher.appendReplacement( converted, Matcher.quoteReplacement( replacement ) );
        }
        matcher.appendTail( converted );
        return converted.toString( );
    }

    private String normalizeIdentifierToken( String rawIdentifier )
    {
        StringBuilder normalized = new StringBuilder( );
        int index = 0;
        while( index < rawIdentifier.length( ) )
        {
            char current = rawIdentifier.charAt( index );
            if( Character.isWhitespace( current ) )
            {
                index++;
                continue;
            }
            if( current == '.' )
            {
                normalized.append( '.' );
                index++;
                continue;
            }

            if( current == '`' || current == '"' )
            {
                char quote = current;
                index++;
                StringBuilder part = new StringBuilder( );
                while( index < rawIdentifier.length( ) )
                {
                    char character = rawIdentifier.charAt( index++ );
                    if( character == quote )
                    {
                        if( index < rawIdentifier.length( ) && rawIdentifier.charAt( index ) == quote )
                        {
                            part.append( quote );
                            index++;
                        }
                        else
                        {
                            break;
                        }
                    }
                    else
                    {
                        part.append( character );
                    }
                }
                normalized.append( quoteIdentifier( part.toString( ).toLowerCase( Locale.ROOT ) ) );
            }
            else
            {
                int start = index;
                while( index < rawIdentifier.length( ) && rawIdentifier.charAt( index ) != '.'
                        && !Character.isWhitespace( rawIdentifier.charAt( index ) ) )
                {
                    index++;
                }
                normalized.append( quoteIdentifier(
                        rawIdentifier.substring( start, index ).toLowerCase( Locale.ROOT ) ) );
            }
        }
        return normalized.toString( );
    }

    private String convertTimeZoneSettings( String sql, List<String> warnings )
    {
        Pattern pattern = Pattern.compile(
                "(?im)^[ \\t]*SET\\s+time_zone\\s*=\\s*([^;]+);");
        Matcher matcher = pattern.matcher( sql );
        StringBuffer converted = new StringBuffer( );
        while( matcher.find( ) )
        {
            String sourceZone = matcher.group( 1 ).trim( ).replace( "'", "" ).replace( "\"", "" );
            if( !sourceZone.equalsIgnoreCase( "UTC" ) && !sourceZone.equals( "+00:00" )
                    && !sourceZone.equals( "+00:00:00" ) )
            {
                String warning = "MySQL session time_zone was normalized to UTC; review timestamp semantics.";
                if( !warnings.contains( warning ) )
                {
                    warnings.add( warning );
                }
            }
            matcher.appendReplacement( converted, Matcher.quoteReplacement( "SET TIME ZONE 'UTC';" ) );
        }
        matcher.appendTail( converted );
        return converted.toString( );
    }

    private String convertAlterTableIndexes( String sql )
    {
        Matcher matcher = ALTER_TABLE.matcher( sql );
        StringBuffer converted = new StringBuffer( );
        while( matcher.find( ) )
        {
            String tableName = normalizeIdentifierToken( matcher.group( 1 ) );
            List<String> retainedClauses = new ArrayList<>( );
            List<String> indexes = new ArrayList<>( );

            for( String clause : splitAlterClauses( matcher.group( 2 ) ) )
            {
                Matcher indexMatcher = INDEX_CLAUSE.matcher( clause.trim( ) );
                if( indexMatcher.matches( ) )
                {
                    String uniqueness = indexMatcher.group( 1 ) == null ? "" : "UNIQUE ";
                    String originalIndexName = normalizeIdentifierToken( indexMatcher.group( 2 ) );
                    String indexName = makeSchemaUniqueIndexName( tableName, originalIndexName );
                    indexes.add( "CREATE " + uniqueness + "INDEX " + indexName
                            + " ON " + tableName + " " + indexMatcher.group( 3 ).trim( ) + ";" );
                }
                else
                {
                    retainedClauses.add( clause.trim( ) );
                }
            }

            StringBuilder replacement = new StringBuilder( );
            for( String clause : retainedClauses )
            {
                if( replacement.length( ) > 0 )
                {
                    replacement.append( System.lineSeparator( ) );
                }
                replacement.append( "ALTER TABLE " ).append( tableName ).append( ' ' )
                        .append( clause ).append( ';' );
            }
            for( String index : indexes )
            {
                if( replacement.length( ) > 0 )
                {
                    replacement.append( System.lineSeparator( ) );
                }
                replacement.append( index );
            }
            matcher.appendReplacement( converted, Matcher.quoteReplacement( replacement.toString( ) ) );
        }
        matcher.appendTail( converted );
        return converted.toString( );
    }

    private String makeSchemaUniqueIndexName( String tableName, String indexName )
    {
        String tablePart = identifierLeaf( tableName );
        String indexPart = identifierLeaf( indexName );
        String combined = ( tablePart + "_" + indexPart ).toLowerCase( Locale.ROOT );
        if( combined.length( ) > 54 )
        {
            combined = combined.substring( 0, 45 ) + "_" + Integer.toHexString( combined.hashCode( ) );
        }
        return quoteIdentifier( combined );
    }

    private String identifierLeaf( String normalizedIdentifier )
    {
        int separator = normalizedIdentifier.lastIndexOf( '.' );
        String leaf = separator >= 0 ? normalizedIdentifier.substring( separator + 1 ) : normalizedIdentifier;
        if( leaf.length( ) >= 2 && leaf.charAt( 0 ) == '"' && leaf.charAt( leaf.length( ) - 1 ) == '"' )
        {
            return leaf.substring( 1, leaf.length( ) - 1 ).replace( "\"\"", "\"" );
        }
        return leaf;
    }

    private List<String> splitAlterClauses( String clauses )
    {
        List<String> result = new ArrayList<>( );
        StringBuilder current = new StringBuilder( );
        int parentheses = 0;
        char quote = 0;

        for( int i = 0; i < clauses.length( ); i++ )
        {
            char character = clauses.charAt( i );
            if( quote != 0 )
            {
                current.append( character );
                if( character == quote )
                {
                    if( i + 1 < clauses.length( ) && clauses.charAt( i + 1 ) == quote )
                    {
                        current.append( clauses.charAt( ++i ) );
                    }
                    else
                    {
                        quote = 0;
                    }
                }
                continue;
            }

            if( character == '\'' || character == '"' )
            {
                quote = character;
                current.append( character );
            }
            else if( character == '(' )
            {
                parentheses++;
                current.append( character );
            }
            else if( character == ')' )
            {
                parentheses--;
                current.append( character );
            }
            else if( character == ',' && parentheses == 0 )
            {
                result.add( current.toString( ) );
                current.setLength( 0 );
            }
            else
            {
                current.append( character );
            }
        }
        if( !current.toString( ).isBlank( ) )
        {
            result.add( current.toString( ) );
        }
        return result;
    }

    private String convertLimitSyntax( String sql )
    {
        Matcher matcher = LIMIT_OFFSET_COUNT.matcher( sql );
        StringBuffer converted = new StringBuffer( );
        while( matcher.find( ) )
        {
            matcher.appendReplacement( converted,
                    "LIMIT " + matcher.group( 2 ) + " OFFSET " + matcher.group( 1 ) );
        }
        matcher.appendTail( converted );
        return converted.toString( );
    }

    private String quoteIdentifier( String identifier )
    {
        return "\"" + identifier.replace( "\"", "\"\"" ) + "\"";
    }

    private boolean contains( String text, String regex )
    {
        return Pattern.compile( regex, Pattern.CASE_INSENSITIVE ).matcher( text ).find( );
    }

    private String replace( String text, String regex, String replacement )
    {
        return Pattern.compile( regex, Pattern.CASE_INSENSITIVE ).matcher( text ).replaceAll( replacement );
    }
}
