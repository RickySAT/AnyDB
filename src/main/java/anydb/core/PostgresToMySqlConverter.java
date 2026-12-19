package anydb.core;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public final class PostgresToMySqlConverter
{
    public ConversionResult convert ( String postgresSql )
    {
        if ( postgresSql == null || postgresSql.isBlank ( ) )
        {
            throw new IllegalArgumentException ( "Paste or load PostgreSQL SQL first." );
        }

        List<String> warnings = new ArrayList<> ( );
        String sql = postgresSql;
        if ( Pattern.compile ( "(?i)\\b(?:SERIAL|BIGSERIAL|GENERATED\\s+BY\\s+DEFAULT\\s+AS\\s+IDENTITY)\\b" )
                .matcher ( sql ).find ( ) )
        {
            warnings.add ( "SERIAL and identity columns were mapped to MySQL AUTO_INCREMENT; verify the key and column constraints." );
            sql = sql.replaceAll ( "(?i)\\bBIGSERIAL\\b", "BIGINT AUTO_INCREMENT" );
            sql = sql.replaceAll ( "(?i)\\bSERIAL\\b", "INTEGER AUTO_INCREMENT" );
            sql = sql.replaceAll ( "(?i)\\b(?:GENERATED\\s+BY\\s+DEFAULT\\s+AS\\s+IDENTITY|GENERATED\\s+ALWAYS\\s+AS\\s+IDENTITY)\\b", "AUTO_INCREMENT" );
        }
        sql = sql.replaceAll ( "(?i)\\bBOOLEAN\\b", "TINYINT(1)" );
        sql = sql.replaceAll ( "(?i)\\bTIMESTAMPTZ\\b", "DATETIME" );
        sql = sql.replaceAll ( "(?i)\\bTIMESTAMP\\b", "DATETIME" );
        sql = sql.replaceAll ( "(?i)\\bBYTEA\\b", "LONGBLOB" );
        sql = sql.replaceAll ( "(?i)\\bJSONB\\b", "JSON" );
        sql = sql.replaceAll ( "(?i)\\bJSON\\b", "JSON" );
        sql = sql.replaceAll ( "(?i)\\bILIKE\\b", "LIKE" );
        sql = sql.replaceAll ( "(?i)\\bCOALESCE\\s*\\(", "IFNULL(" );
        sql = sql.replaceAll ( "\\s+~\\s+", " REGEXP " );
        sql = sql.replaceAll ( "\\s+!~\\s+", " NOT REGEXP " );
        sql = convertLimitSyntax ( sql );
        sql = convertQuotedIdentifiers ( sql );

        warnings.add ( "This is a best-effort text conversion, not a full SQL parser. Review types, constraints, functions, and identifier casing before use." );
        return new ConversionResult ( sql, warnings );
    }

    private String convertLimitSyntax ( String sql )
    {
        return Pattern.compile ( "(?i)\\bLIMIT\\s+(\\d+)\\s+OFFSET\\s+(\\d+)" )
                .matcher ( sql ).replaceAll ( "LIMIT $2, $1" );
    }

    private String convertQuotedIdentifiers ( String sql )
    {
        StringBuilder converted = new StringBuilder ( );
        boolean inString = false;
        for ( int index = 0; index < sql.length ( ); index++ )
        {
            char current = sql.charAt ( index );
            if ( current == '\'' )
            {
                converted.append ( current );
                if ( inString && index + 1 < sql.length ( ) && sql.charAt ( index + 1 ) == '\'' )
                {
                    converted.append ( sql.charAt ( ++index ) );
                }
                else
                {
                    inString = !inString;
                }
            }
            else if ( current == '"' && !inString )
            {
                converted.append ( '`' );
            }
            else
            {
                converted.append ( current );
            }
        }
        return converted.toString ( );
    }
}
