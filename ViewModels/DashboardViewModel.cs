
using GameVault.Models;

namespace GameVault.ViewModels;

public class DashboardViewModel
{
    public int TotalGames { get; set; }

    public int CompletedGames { get; set; }

    public int InProgressGames { get; set; }

    public decimal AverageRating { get; set; }

    public List<MyGame> RecentlyAdded { get; set; } = new();

    public MyGame? HighestRated { get; set; }
    public MyGame? LowestRated { get; set; }
}
