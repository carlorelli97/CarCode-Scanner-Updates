package it.carcode.scanner;

import java.util.Locale;

/** Local formatting only. It never stores or submits an activation code. */
final class ActivationForm {
    static final int NAME_LENGTH=40;
    static final String DEFAULT_NAME="Palmare";
    private ActivationForm(){}
    static String code(CharSequence input){
        if(input==null)return null;
        final String value=input.toString().trim();
        return value.matches("[0-9]{6}")?value:null;
    }
    static String name(CharSequence input){
        if(input==null)return null;
        final String value=input.toString().trim();
        if(value.isEmpty()||value.length()>NAME_LENGTH)return null;
        for(int i=0;i<value.length();){
            int cp=value.codePointAt(i);
            if(Character.isISOControl(cp)||Character.getType(cp)==Character.FORMAT)return null;
            i+=Character.charCount(cp);
        }
        return value;
    }
    static String rejected(String reason){
        final String text=reason==null?"":reason.toLowerCase(Locale.ROOT);
        if(text.contains("scaduto")&&text.contains("otp"))
            return "Codice non valido o scaduto. Controlla le 6 cifre. Se è scaduto, genera un nuovo codice in CarCode Windows usando lo stesso ID.";
        if(text.equals("otp non valido"))
            return "Codice non riconosciuto. Controlla le 6 cifre e l’ID riportato in CarCode Windows.";
        if(text.equals("palmare già associato"))
            return "Questo palmare risulta già associato. Verifica lo stato in CarCode Windows prima di generare un altro codice.";
        if(text.equals("limite palmari raggiunto"))
            return "La licenza non ha posti disponibili per altri palmari. Contatta l’amministratore.";
        if(text.equals("licenza aziendale o pc non attivi"))
            return "La licenza aziendale o il PC non risultano attivi. Controllali in CarCode Windows.";
        return "Il servizio non ha accettato l’associazione. Verifica lo stato in CarCode Windows prima di generare un altro codice.";
    }
}
