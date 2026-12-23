
using GameVault.Services;

namespace GameVault.ViewModels;

public class GameSearchViewModel
{
    public string Query { get; set; } = string.Empty;

    public List<RawgGame> Results { get; set; } = new();

    public List<RawgGame> TrendingGames { get; set; } = new();
}
