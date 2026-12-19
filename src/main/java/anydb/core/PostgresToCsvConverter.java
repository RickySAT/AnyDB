package anydb.core;

import java.util.ArrayList;
import java.util.List;

public final class PostgresToCsvConverter
{
    public String convert ( String sql )
    {
        if ( sql == null || sql.isBlank ( ) )
        {
            throw new IllegalArgumentException ( "Paste or load PostgreSQL INSERT SQL first." );
        }

        List<String> columns = null;
        List<List<String>> rows = new ArrayList<> ( );
        int cursor = 0;
        while ( cursor < sql.length ( ) )
        {
            int insertStart = findKeyword ( sql, "INSERT", cursor );
            if ( insertStart < 0 )
            {
                break;
            }
            int valuesStart = findKeyword ( sql, "VALUES", insertStart + 6 );
            if ( valuesStart < 0 )
            {
                throw new IllegalArgumentException ( "INSERT statement is missing VALUES." );
            }

            int openColumns = sql.indexOf ( '(', insertStart );
            if ( openColumns < 0 || openColumns > valuesStart )
            {
                throw new IllegalArgumentException ( "INSERT statement must include a column list." );
            }
            int closeColumns = findClosingParenthesis ( sql, openColumns );
            if ( closeColumns < 0 || closeColumns > valuesStart )
            {
                throw new IllegalArgumentException ( "Invalid INSERT column list." );
            }
            List<String> currentColumns = parseColumnList ( sql.substring ( openColumns + 1, closeColumns ) );
            if ( columns == null )
            {
                columns = currentColumns;
            }
            else if ( !columns.equals ( currentColumns ) )
            {
                throw new IllegalArgumentException ( "All INSERT statements must use the same column list." );
            }

            int rowCursor = valuesStart + 6;
            while ( rowCursor < sql.length ( ) )
            {
                rowCursor = skipWhitespaceAndSeparators ( sql, rowCursor );
                if ( rowCursor >= sql.length ( ) || sql.charAt ( rowCursor ) != '(' )
                {
                    break;
                }
                int rowEnd = findClosingParenthesis ( sql, rowCursor );
                if ( rowEnd < 0 )
                {
                    throw new IllegalArgumentException ( "Invalid INSERT values list." );
                }
                List<String> row = parseValues ( sql.substring ( rowCursor + 1, rowEnd ) );
                if ( row.size ( ) != columns.size ( ) )
                {
                    throw new IllegalArgumentException ( "INSERT row has " + row.size ( )
                            + " values; expected " + columns.size ( ) + "." );
                }
                rows.add ( row );
                rowCursor = rowEnd + 1;
                if ( rowCursor >= sql.length ( ) || sql.charAt ( rowCursor ) != ',' )
                {
                    break;
                }
                rowCursor++;
            }
            cursor = Math.max ( rowCursor, valuesStart + 6 );
        }

        if ( columns == null || rows.isEmpty ( ) )
        {
            throw new IllegalArgumentException ( "No supported INSERT statements with explicit columns and VALUES were found." );
        }

        StringBuilder csv = new StringBuilder ( );
        appendCsvRow ( csv, columns );
        for ( List<String> row : rows )
        {
            appendCsvRow ( csv, row );
        }
        return csv.toString ( );
    }

    private int findKeyword ( String text, String keyword, int start )
    {
        for ( int index = start; index <= text.length ( ) - keyword.length ( ); index++ )
        {
            if ( text.regionMatches ( true, index, keyword, 0, keyword.length ( ) )
                    && ( index == 0 || !Character.isLetterOrDigit ( text.charAt ( index - 1 ) ) )
                    && ( index + keyword.length ( ) == text.length ( )
                    || !Character.isLetterOrDigit ( text.charAt ( index + keyword.length ( ) ) ) ) )
            {
                return index;
            }
        }
        return -1;
    }

    private int findClosingParenthesis ( String text, int open )
    {
        int depth = 0;
        boolean inString = false;
        boolean inIdentifier = false;
        for ( int index = open; index < text.length ( ); index++ )
        {
            char current = text.charAt ( index );
            if ( inString )
            {
                if ( current == '\'' )
                {
                    if ( index + 1 < text.length ( ) && text.charAt ( index + 1 ) == '\'' )
                    {
                        index++;
                    }
                    else
                    {
                        inString = false;
                    }
                }
            }
            else if ( inIdentifier )
            {
                if ( current == '"' )
                {
                    if ( index + 1 < text.length ( ) && text.charAt ( index + 1 ) == '"' )
                    {
                        index++;
                    }
                    else
                    {
                        inIdentifier = false;
                    }
                }
            }
            else if ( current == '\'' )
            {
                inString = true;
            }
            else if ( current == '"' )
            {
                inIdentifier = true;
            }
            else if ( current == '(' )
            {
                depth++;
            }
            else if ( current == ')' && --depth == 0 )
            {
                return index;
            }
        }
        return -1;
    }

    private List<String> parseColumnList ( String text )
    {
        List<String> result = new ArrayList<> ( );
        for ( String column : splitTopLevel ( text ) )
        {
            String clean = column.trim ( );
            if ( clean.startsWith ( "\"" ) && clean.endsWith ( "\"" ) )
            {
                clean = clean.substring ( 1, clean.length ( ) - 1 ).replace ( "\"\"", "\"" );
            }
            result.add ( clean );
        }
        return result;
    }

    private List<String> parseValues ( String text )
    {
        List<String> values = new ArrayList<> ( );
        for ( String raw : splitTopLevel ( text ) )
        {
            String value = raw.trim ( );
            if ( value.length ( ) >= 2 && value.charAt ( 0 ) == '\'' && value.charAt ( value.length ( ) - 1 ) == '\'' )
            {
                value = value.substring ( 1, value.length ( ) - 1 ).replace ( "''", "'" );
            }
            else if ( value.equalsIgnoreCase ( "NULL" ) )
            {
                value = "";
            }
            values.add ( value );
        }
        return values;
    }

    private List<String> splitTopLevel ( String text )
    {
        List<String> result = new ArrayList<> ( );
        int start = 0;
        int depth = 0;
        boolean inString = false;
        boolean inIdentifier = false;
        for ( int index = 0; index < text.length ( ); index++ )
        {
            char current = text.charAt ( index );
            if ( inString )
            {
                if ( current == '\'' )
                {
                    if ( index + 1 < text.length ( ) && text.charAt ( index + 1 ) == '\'' )
                    {
                        index++;
                    }
                    else
                    {
                        inString = false;
                    }
                }
            }
            else if ( inIdentifier )
            {
                if ( current == '"' )
                {
                    if ( index + 1 < text.length ( ) && text.charAt ( index + 1 ) == '"' )
                    {
                        index++;
                    }
                    else
                    {
                        inIdentifier = false;
                    }
                }
            }
            else if ( current == '\'' )
            {
                inString = true;
            }
            else if ( current == '"' )
            {
                inIdentifier = true;
            }
            else if ( current == '(' )
            {
                depth++;
            }
            else if ( current == ')' )
            {
                depth--;
            }
            else if ( current == ',' && depth == 0 )
            {
                result.add ( text.substring ( start, index ) );
                start = index + 1;
            }
        }
        result.add ( text.substring ( start ) );
        return result;
    }

    private int skipWhitespaceAndSeparators ( String text, int start )
    {
        int index = start;
        while ( index < text.length ( )
                && ( Character.isWhitespace ( text.charAt ( index ) ) || text.charAt ( index ) == ';' ) )
        {
            index++;
        }
        return index;
    }

    private void appendCsvRow ( StringBuilder output, List<String> values )
    {
        for ( int index = 0; index < values.size ( ); index++ )
        {
            if ( index > 0 )
            {
                output.append ( ',' );
            }
            String value = values.get ( index );
            output.append ( '"' ).append ( value.replace ( "\"", "\"\"" ) ).append ( '"' );
        }
        output.append ( '\n' );
    }
}
