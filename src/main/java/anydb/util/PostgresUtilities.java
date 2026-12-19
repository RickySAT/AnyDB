package anydb.util;

public final class PostgresUtilities
{
    private PostgresUtilities ( )
    {
    }

    public static String quoteIdentifier ( String identifier )
    {
        if ( identifier == null || identifier.isBlank ( ) )
        {
            throw new IllegalArgumentException ( "Identifier is required." );
        }
        return "\"" + identifier.trim ( ).replace ( "\"", "\"\"" ) + "\"";
    }
}
