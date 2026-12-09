package model;

import websocket.commands.UserGameCommand;

public class ResignCommand extends UserGameCommand {
    private final String visitorName;

    public ResignCommand(String visitorName, String authToken, Integer gameID) {
        super(CommandType.RESIGN, authToken, gameID);
        this.visitorName = visitorName;
    }

    public String getVisitorName() { return visitorName; }
}