package model;

import websocket.commands.UserGameCommand;

public class LeaveCommand extends UserGameCommand {
    private final String visitorName;

    public LeaveCommand(String visitorName, String authToken, Integer gameID) {
        super(CommandType.LEAVE, authToken, gameID);
        this.visitorName = visitorName;
    }

    public String getVisitorName() { return visitorName; }
}